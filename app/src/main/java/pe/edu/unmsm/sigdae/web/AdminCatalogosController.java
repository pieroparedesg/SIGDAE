package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.Map;
import java.util.Comparator;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.unmsm.sigdae.admin.AdminException;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Catalogo;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;

/**
 * Catalogos del administrador de datos: modalidades, monedas, fiscalias, especialidades y rangos (crear, editar y
 * borrar solo si no estan en uso) y los estados de denuncia (solo lectura). Esta bajo /admin: el interceptor responde
 * 403 a cualquier otro rol.
 */
@Controller
public class AdminCatalogosController {

    private static final Logger log = LoggerFactory.getLogger(AdminCatalogosController.class);
    static final String MSG_BD = "No se pudo completar la operación en este momento. No se modificó nada: intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).";

    public record ItemVista(long id, String etiqueta, String nombre, String simbolo, long enUso, boolean protegido,
                            boolean eliminable, String candado) { }

    public record Pestana(Catalogo catalogo, int total) { }

    private final AdminRepository repo;
    private final Etiquetas etiquetas;
    private final PanelAdmin panel;

    public AdminCatalogosController(AdminRepository repo, Etiquetas etiquetas, PanelAdmin panel) {
        this.repo = repo;
        this.panel = panel;
        this.etiquetas = etiquetas;
    }

    // ---- lista ------------------------------------------------------------------------------------------------
    @GetMapping("/admin")
    public String lista(@RequestParam(defaultValue = "modalidades") String tipo, HttpSession s, Model m) {
        SesionUsuario u = sesion(s);
        Catalogo c = Catalogo.deSlug(tipo).orElse(Catalogo.MODALIDADES);
        m.addAttribute("u", u);
        m.addAttribute("catalogo", c);
        try {
            PanelAdmin.Panel p = panel.datos();
            m.addAttribute("pestanas", Arrays.stream(Catalogo.values()).map(x -> new Pestana(x, p.catalogos().get(x).size())).toList());
            List<Item> items = repo.catalogo(c);
            m.addAttribute("items", vistas(c, items));
            m.addAttribute("uso", grafico(c, items));
        } catch (SQLException e) {
            log.warn("No se pudo leer el catálogo {} (ORA-{})", c.slug(), String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", MSG_BD);
        }
        return "admin-catalogos";
    }

    // ---- crear -------------------------------------------------------------------------------------------------
    @PostMapping("/admin/catalogos/{tipo}")
    public String crear(@PathVariable String tipo, @RequestParam(defaultValue = "") String nombre,
                        @RequestParam(defaultValue = "") String simbolo, RedirectAttributes ra) {
        Catalogo c = Catalogo.deSlug(tipo).orElse(null);
        if (c == null) {
            return "redirect:/admin";
        }
        ra.addFlashAttribute("nombrePrevio", nombre);
        ra.addFlashAttribute("simboloPrevio", simbolo);
        try {
            if (!c.editable()) {
                throw new AdminException("Los estados de denuncia no se pueden crear: los usan las reglas del sistema.");
            }
            String n = c.conCodigo() ? codigo(nombre) : nombre(nombre);
            String sim = c.conCodigo() ? simbolo(simbolo) : null;
            sinDuplicado(c, repo.catalogo(c), -1, n);
            repo.crearItem(c, n, sim);
            ra.getFlashAttributes().remove("nombrePrevio");
            ra.getFlashAttributes().remove("simboloPrevio");
            ra.addFlashAttribute("exito", "Se creó " + articulo(c) + " «" + n + "».");
        } catch (AdminException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (SQLException e) {
            fallo(e, ra);
        }
        return "redirect:/admin?tipo=" + c.slug();
    }

    // ---- editar ----------------------------------------------------------------------------------------------------
    @GetMapping("/admin/catalogos/{tipo}/{id}")
    public String formulario(@PathVariable String tipo, @PathVariable long id, HttpSession s, Model m, RedirectAttributes ra) {
        Catalogo c = Catalogo.deSlug(tipo).orElse(null);
        if (c == null) {
            return "redirect:/admin";
        }
        try {
            Optional<ItemVista> it = vistas(c, repo.catalogo(c)).stream().filter(v -> v.id() == id).findFirst();
            if (it.isEmpty()) {
                ra.addFlashAttribute("error", "El registro indicado ya no existe.");
                return "redirect:/admin?tipo=" + c.slug();
            }
            m.addAttribute("u", sesion(s));
            m.addAttribute("catalogo", c);
            m.addAttribute("item", it.get());
            return "admin-catalogo-form";
        } catch (SQLException e) {
            fallo(e, ra);
            return "redirect:/admin?tipo=" + c.slug();
        }
    }

    @PostMapping("/admin/catalogos/{tipo}/{id}")
    public String guardar(@PathVariable String tipo, @PathVariable long id, @RequestParam(defaultValue = "") String nombre,
                          @RequestParam(defaultValue = "") String simbolo, RedirectAttributes ra) {
        Catalogo c = Catalogo.deSlug(tipo).orElse(null);
        if (c == null) {
            return "redirect:/admin";
        }
        try {
            ItemVista actual = buscar(c, id);
            if (actual.protegido()) {
                throw new AdminException("«" + actual.etiqueta() + "» lo usan las reglas del sistema: no se puede renombrar.");
            }
            String n = c.conCodigo() ? codigo(nombre) : nombre(nombre);
            sinDuplicado(c, repo.catalogo(c), id, n);
            repo.editarItem(c, id, n, c.conCodigo() ? simbolo(simbolo) : null);
            ra.addFlashAttribute("exito", "Se guardaron los cambios de «" + n + "».");
            return "redirect:/admin?tipo=" + c.slug();
        } catch (AdminException e) {
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("nombrePrevio", nombre);
            ra.addFlashAttribute("simboloPrevio", simbolo);
        } catch (SQLException e) {
            fallo(e, ra);
        }
        return "redirect:/admin/catalogos/" + c.slug() + "/" + id;
    }

    // ---- eliminar ------------------------------------------------------------------------------------------------------
    @PostMapping("/admin/catalogos/{tipo}/{id}/eliminar")
    public String eliminar(@PathVariable String tipo, @PathVariable long id, RedirectAttributes ra) {
        Catalogo c = Catalogo.deSlug(tipo).orElse(null);
        if (c == null) {
            return "redirect:/admin";
        }
        try {
            ItemVista actual = buscar(c, id);
            if (actual.protegido()) {
                throw new AdminException("«" + actual.etiqueta() + "» lo usan las reglas del sistema: no se puede eliminar.");
            }
            if (actual.enUso() > 0) {
                throw new AdminException("No se puede eliminar «" + actual.etiqueta() + "»: lo usan " + actual.enUso() + " "
                        + c.usoEn() + ". Solo se pueden eliminar los registros que nada usa.");
            }
            repo.eliminarItem(c, id, actual.etiqueta());
            ra.addFlashAttribute("exito", "Se eliminó «" + actual.etiqueta() + "».");
        } catch (AdminException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (SQLException e) {
            fallo(e, ra);
        }
        return "redirect:/admin?tipo=" + c.slug();
    }

    // ---- utilidades -------------------------------------------------------------------------------------------------------
    private List<ItemVista> vistas(Catalogo c, List<Item> items) {
        List<ItemVista> r = new ArrayList<>();
        for (Item i : items) {
            boolean prot = c.esProtegido(i.nombre());
            String etiqueta = switch (c) {
                case MODALIDADES -> etiquetas.modalidad(i.nombre()).texto();
                case RANGOS -> etiquetas.rango(i.nombre());
                case ESPECIALIDADES -> etiquetas.especialidad(i.nombre());
                case ESTADOS -> etiquetas.estado(i.nombre()).texto();
                case FISCALIAS -> etiquetas.fiscalia(i.nombre());
                default -> i.nombre();
            };
            String candado = !c.editable() ? "Solo lectura: lo usan las reglas del sistema"
                    : prot ? "Protegido: lo usan las reglas del sistema"
                    : i.enUso() > 0 ? "En uso por " + c.uso(i.enUso()) : null;
            r.add(new ItemVista(i.id(), etiqueta, i.nombre(), i.simbolo(), i.enUso(), prot, candado == null, candado));
        }
        return r;
    }

    /** Barras de uso: rangos por jerarquia y lo demas de mayor a menor; las modalidades con su color de siempre. */
    private List<AnalisisAdmin.Barra> grafico(Catalogo c, List<Item> items) {
        Map<Long, String> texto = new HashMap<>();
        vistas(c, items).forEach(v -> texto.put(v.id(), v.etiqueta()));
        Comparator<Item> mayor = Comparator.comparingLong(Item::enUso).reversed().thenComparingLong(Item::id);
        return AnalisisAdmin.barras(items, i -> texto.get(i.id()),
                i -> c == Catalogo.MODALIDADES ? etiquetas.modalidad(i.nombre()).color() : c.color(), null,
                c == Catalogo.RANGOS ? Comparator.comparingInt(i -> etiquetas.ordenRango(i.nombre())) : mayor);
    }

    private ItemVista buscar(Catalogo c, long id) throws SQLException, AdminException {
        return vistas(c, repo.catalogo(c)).stream().filter(v -> v.id() == id).findFirst()
                .orElseThrow(() -> new AdminException("El registro indicado ya no existe. Actualice la lista."));
    }

    /**
     * El nombre no puede repetir el de otro registro ni el texto en español con que la aplicacion muestra los
     * valores sembrados (por ejemplo «Extorsión telefónica» para PHONE_EXTORTION): se verian dos iguales.
     */
    private void sinDuplicado(Catalogo c, List<Item> items, long idPropio, String n) throws AdminException {
        for (ItemVista v : vistas(c, items)) {
            if (v.id() != idPropio && (v.nombre().equalsIgnoreCase(n) || v.etiqueta().equalsIgnoreCase(n))) {
                throw new AdminException("Ya existe " + articulo(c) + " «" + v.etiqueta() + "». Elija otro nombre para que no se confundan.");
            }
        }
    }

    private static String articulo(Catalogo c) {
        return c.conArticulo();
    }

    static String nombre(String texto) throws AdminException {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty() || t.length() > 100) {
            throw new AdminException("Escriba el nombre (de 1 a 100 caracteres).");
        }
        return t;
    }

    private static String codigo(String texto) throws AdminException {
        String t = texto == null ? "" : texto.trim().toUpperCase();
        if (!t.matches("[A-Z]{3}")) {
            throw new AdminException("El código de la moneda son 3 letras, por ejemplo PEN.");
        }
        return t;
    }

    private static String simbolo(String texto) throws AdminException {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty() || t.length() > 5) {
            throw new AdminException("Escriba el símbolo de la moneda (hasta 5 caracteres).");
        }
        return t;
    }

    private static void fallo(SQLException e, RedirectAttributes ra) {
        log.warn("Fallo de base de datos en catálogos (ORA-{})", String.format("%05d", e.getErrorCode()));
        ra.addFlashAttribute("error", MSG_BD);
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
