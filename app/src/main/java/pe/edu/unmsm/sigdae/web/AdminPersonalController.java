package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.unmsm.sigdae.admin.AdminException;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Catalogo;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.admin.Datos.Pagina;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/** Personal: listar oficiales, crear y editar (rango, comisaria, especialidad, activo o inactivo). */
@Controller
public class AdminPersonalController {

    private static final Logger log = LoggerFactory.getLogger(AdminPersonalController.class);
    private static final int TAMANO = 25;
    private static final List<Integer> TAMANOS = List.of(25, 50, 100);

    /** Valores del formulario tal como llegan (texto), para validarlos y volver a mostrarlos. */
    public record FormOficial(String cip, String nombres, String apellidos, String comisariaId, String rangoId,
                              String especialidadId, String supervisorId, String estado) {
        static FormOficial vacio() {
            return new FormOficial("", "", "", "", "", "", "", "ACTIVE");
        }

        static FormOficial de(Oficial o) {
            return new FormOficial(o.cip(), o.nombres(), o.apellidos(), String.valueOf(o.comisariaId()),
                    String.valueOf(o.rangoId()), String.valueOf(o.especialidadId()),
                    o.supervisorId() == null ? "" : String.valueOf(o.supervisorId()), o.estado());
        }
    }

    private final AdminRepository repo;
    private final Etiquetas etiquetas;

    private final Nomina nomina;
    private final PanelAdmin panel;

    public AdminPersonalController(AdminRepository repo, Etiquetas etiquetas, Nomina nomina, PanelAdmin panel) {
        this.panel = panel;
        this.repo = repo;
        this.nomina = nomina;
        this.etiquetas = etiquetas;
    }

    // ---- lista --------------------------------------------------------------------------------------------------------
    /** Encabezado ordenable: {@code dir} es la direccion que pide el enlace; {@code aria} la que esta activa. */
    public record Columna(String clave, String texto, String dir, String aria) { }

    @GetMapping("/admin/personal")
    public String lista(@RequestParam(required = false) String comisaria, @RequestParam(required = false) String rango,
                        @RequestParam(required = false) String especialidad, @RequestParam(required = false) String estado,
                        @RequestParam(required = false) String q, @RequestParam(required = false) String repetidos,
                        @RequestParam(required = false) String orden, @RequestParam(required = false) String dir,
                        @RequestParam(required = false) String vista, @RequestParam(required = false) Integer tam,
                        @RequestParam(defaultValue = "1") int pagina, HttpSession s, Model m) {
        // los enlaces con filtros van a la tabla global; sin filtros se entra por comisaria
        boolean todos = "todos".equals(vista) || java.util.stream.Stream.of(q, rango, especialidad, estado, repetidos, orden)
                .anyMatch(x -> x != null && !x.isBlank());
        if (!todos) {
            return porComisaria(largo(comisaria), pagina, s, m);
        }
        m.addAttribute("vista", "todos");
        String clave = List.of("nombre", "comisaria", "estado").contains(nz(orden)) ? orden : "rango";
        boolean desc = "desc".equals(dir);
        boolean soloRepetidos = "1".equals(repetidos);
        int tamano = tam != null && TAMANOS.contains(tam) ? tam : TAMANO;
        m.addAttribute("tamanos", TAMANOS);
        m.addAttribute("tamano", tamano);
        m.addAttribute("u", sesion(s));
        m.addAttribute("filtros", Map.of("tam", tamano == TAMANO ? "" : String.valueOf(tamano), "comisaria", nz(comisaria), "rango", nz(rango), "especialidad", nz(especialidad),
                "estado", nz(estado), "q", nz(q), "repetidos", soloRepetidos ? "1" : "",
                "orden", clave.equals("rango") && !desc ? "" : clave, "dir", desc ? "desc" : ""));
        List<Columna> columnas = new ArrayList<>();
        for (String[] c : new String[][] {{"nombre", "Nombre"}, {"comisaria", "Comisaría"}, {"rango", "Rango"}, {"estado", "Estado"}}) {
            boolean activa = c[0].equals(clave);
            columnas.add(new Columna(c[0], c[1], activa && !desc ? "desc" : "", activa ? (desc ? "descending" : "ascending") : null));
        }
        m.addAttribute("cols", columnas);
        m.addAttribute("ordenTexto", switch (clave) {
            case "nombre" -> "apellidos y nombres";
            case "comisaria" -> "comisaría (N.°) y apellidos";
            case "estado" -> "estado, comisaría y apellidos";
            default -> "jerarquía y apellidos";
        } + (desc ? ", invertido" : ""));
        try {
            Nomina.Datos n = nomina.datos();
            Long c = largo(comisaria), r = largo(rango), e = largo(especialidad);
            boolean conEstado = "ACTIVE".equals(estado) || "INACTIVE".equals(estado);
            List<Oficial> filas = new ArrayList<>(Nomina.buscar(n.oficiales(), q).stream()
                    .filter(o -> c == null || o.comisariaId() == c)
                    .filter(o -> r == null || o.rangoId() == r)
                    .filter(o -> e == null || o.especialidadId() == e)
                    .filter(o -> !conEstado || o.estado().equals(estado))
                    .filter(o -> !soloRepetidos || n.repetidos().contains(o.id())).toList());
            filas.sort(orden(clave, desc, soloRepetidos));
            int paginas = Math.max(1, (filas.size() + tamano - 1) / tamano);
            int actual = Math.min(Math.max(1, pagina), paginas);
            m.addAttribute("pag", new Pagina<>(filas.subList((actual - 1) * tamano, Math.min(filas.size(), actual * tamano)),
                    filas.size(), actual, tamano));
            opciones(m);
        } catch (SQLException e) {
            log.warn("No se pudo leer el personal (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", AdminCatalogosController.MSG_BD);
        }
        return "admin-personal";
    }

    /** Vista maestro-detalle: la lista de comisarias a la izquierda y la elegida a la derecha. */
    private String porComisaria(Long comisaria, int pagina, HttpSession s, Model m) {
        m.addAttribute("u", sesion(s));
        m.addAttribute("vista", "comisaria");
        try {
            var comisarias = panel.datos().comisarias();
            Nomina.Datos n = nomina.datos();
            var elegida = comisarias.stream().filter(c -> comisaria != null && c.id() == comisaria).findFirst()
                    .orElse(comisarias.isEmpty() ? null : comisarias.get(0));
            m.addAttribute("renglones", PersonalComisaria.renglones(comisarias, n.oficiales()));
            if (elegida != null) {
                m.addAttribute("elegida", elegida);
                m.addAttribute("detalle", PersonalComisaria.detalle(elegida.id(), n.oficiales(), etiquetas, pagina));
            }
        } catch (SQLException e) {
            log.warn("No se pudo leer el personal (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", AdminCatalogosController.MSG_BD);
        }
        return "admin-personal";
    }

    /** La nomina ya llega ordenada por comisaria y apellidos; el orden pedido se aplica sobre esa base (es estable). */
    private Comparator<Oficial> orden(String clave, boolean desc, boolean repetidos) {
        Comparator<Oficial> apellidos = Comparator.<Oficial, String>comparing(o -> Nomina.plano(o.apellidos()))
                .thenComparing(o -> Nomina.plano(o.nombres()));
        Comparator<Oficial> principal = switch (clave) {
            case "nombre" -> apellidos;
            case "comisaria" -> Comparator.comparingLong(Oficial::comisariaId);
            case "estado" -> Comparator.comparing(Oficial::estado);   // ACTIVE antes que INACTIVE
            default -> Comparator.comparingInt(o -> etiquetas.ordenRango(o.rango()));
        };
        if (desc) {
            principal = principal.reversed();
        }
        if (clave.equals("rango")) {
            principal = principal.thenComparing(apellidos);
        } else if (clave.equals("comisaria") && repetidos) {
            principal = principal.thenComparing(apellidos);
        }
        return principal;
    }

    // ---- crear / editar -----------------------------------------------------------------------------------------------
    @GetMapping("/admin/personal/nuevo")
    public String nuevo(HttpSession s, Model m) {
        return formulario(sesion(s), null, FormOficial.vacio(), Map.of(), null, m);
    }

    @GetMapping("/admin/personal/{id}")
    public String editar(@PathVariable long id, HttpSession s, Model m, RedirectAttributes ra) {
        try {
            Optional<Oficial> o = repo.oficial(id);
            if (o.isEmpty()) {
                ra.addFlashAttribute("error", "El oficial indicado ya no existe.");
                return "redirect:/admin/personal";
            }
            return formulario(sesion(s), o.get(), FormOficial.de(o.get()), Map.of(), null, m);
        } catch (SQLException e) {
            log.warn("No se pudo leer el oficial (ORA-{})", String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", AdminCatalogosController.MSG_BD);
            return "redirect:/admin/personal";
        }
    }

    @PostMapping("/admin/personal/nuevo")
    public String crear(@ModelAttribute FormOficial f, HttpSession s, Model m, RedirectAttributes ra) {
        return guardar(null, f, s, m, ra);
    }

    @PostMapping("/admin/personal/{id}")
    public String actualizar(@PathVariable long id, @ModelAttribute FormOficial f, HttpSession s, Model m, RedirectAttributes ra) {
        return guardar(id, f, s, m, ra);
    }

    private String guardar(Long id, FormOficial f, HttpSession s, Model m, RedirectAttributes ra) {
        SesionUsuario u = sesion(s);
        Oficial actual = null;
        try {
            if (id != null) {
                Optional<Oficial> o = repo.oficial(id);
                if (o.isEmpty()) {
                    ra.addFlashAttribute("error", "El oficial indicado ya no existe.");
                    return "redirect:/admin/personal";
                }
                actual = o.get();
            }
            Map<String, String> errores = new java.util.LinkedHashMap<>();
            Oficial nuevo = validar(id, f, actual, errores);
            if (!errores.isEmpty()) {
                return formulario(u, actual, f, errores, "Revise los campos marcados.", m);
            }
            if (id == null) {
                long creado = repo.crearOficial(nuevo);
                ra.addFlashAttribute("exito", "Se creó el oficial CIP " + nuevo.cip() + " (" + nuevo.nombreCompleto() + ").");
                return "redirect:/admin/personal?q=" + nuevo.cip() + "&creado=" + creado;
            }
            repo.editarOficial(nuevo);
            ra.addFlashAttribute("exito", "Se guardaron los cambios del oficial CIP " + nuevo.cip() + ".");
            return "redirect:/admin/personal?q=" + nuevo.cip();
        } catch (AdminException e) {
            return formularioSeguro(u, actual, f, e.getMessage(), m);
        } catch (SQLException e) {
            log.warn("Fallo de base de datos al guardar un oficial (ORA-{})", String.format("%05d", e.getErrorCode()));
            return formularioSeguro(u, actual, f, AdminCatalogosController.MSG_BD, m);
        }
    }

    /** Valida el formulario y las reglas: supervisor de la misma comisaria, caso activos y comisario unico responsable. */
    private Oficial validar(Long id, FormOficial f, Oficial actual, Map<String, String> errores)
            throws SQLException, AdminException {
        String cip = limpio(f.cip());
        if (!cip.matches("[A-Za-z0-9]{1,10}")) errores.put("cip", "El CIP lleva de 1 a 10 letras o números.");
        String nombres = limpio(f.nombres());
        if (nombres.isEmpty() || nombres.length() > 60) errores.put("nombres", "Escriba los nombres (hasta 60 caracteres).");
        String apellidos = limpio(f.apellidos());
        if (apellidos.isEmpty() || apellidos.length() > 60) errores.put("apellidos", "Escriba los apellidos (hasta 60 caracteres).");

        List<Opcion> comisarias = repo.opcionesComisarias();
        List<Item> rangos = repo.catalogo(Catalogo.RANGOS), especialidades = repo.catalogo(Catalogo.ESPECIALIDADES);
        Long comisaria = idDe(f.comisariaId(), comisarias.stream().map(Opcion::id).toList());
        Long rango = idDe(f.rangoId(), rangos.stream().map(Item::id).toList());
        Long especialidad = idDe(f.especialidadId(), especialidades.stream().map(Item::id).toList());
        if (comisaria == null) errores.put("comisariaId", "Elija la comisaría.");
        if (rango == null) errores.put("rangoId", "Elija el rango.");
        if (especialidad == null) errores.put("especialidadId", "Elija la especialidad.");
        String estado = limpio(f.estado());
        if (!estado.equals("ACTIVE") && !estado.equals("INACTIVE")) errores.put("estado", "Elija si está activo o inactivo.");

        Long supervisor = null;
        if (!limpio(f.supervisorId()).isEmpty()) {
            if (comisaria != null) {
                supervisor = idDe(f.supervisorId(), repo.supervisores(comisaria, etiquetas::rango).stream().map(Opcion::id).toList());
            }
            if (supervisor == null) {
                errores.put("supervisorId", "El supervisor debe ser un teniente, capitán o comisario activo de la misma comisaría.");
            } else if (id != null && supervisor.equals(id)) {
                errores.put("supervisorId", "Un oficial no puede ser su propio supervisor.");
                supervisor = null;
            }
        }
        if (!errores.isEmpty()) {
            return null;
        }

        String rangoNombre = rangos.stream().filter(r -> r.id() == rango).findFirst().map(Item::nombre).orElse("");
        // Una comisaria no debe quedarse sin comisario activo por un cambio de rango, estado o comisaria.
        if (actual != null && "COMMANDER".equals(actual.rango()) && "ACTIVE".equals(actual.estado())) {
            boolean sigue = "COMMANDER".equals(rangoNombre) && "ACTIVE".equals(estado) && comisaria == actual.comisariaId();
            if (!sigue && repo.comisariosActivos(actual.comisariaId(), actual.id()) == 0) {
                throw new AdminException(actual.nombreCompleto() + " es el único comisario activo de " + actual.comisaria()
                        + ". Designe primero a otro comisario antes de cambiar su rango, su estado o su comisaría.");
            }
        }
        // Un oficial con casos activos como detective principal no pasa a inactivo.
        if (actual != null && "INACTIVE".equals(estado) && !"INACTIVE".equals(actual.estado()) && actual.casosActivos() > 0) {
            throw new AdminException("No se puede pasar a inactivo a " + actual.nombreCompleto() + ": lleva "
                    + actual.casosActivos() + " casos activos como detective principal. Reasigne o cierre esos casos primero.");
        }
        return new Oficial(id == null ? 0 : id, cip, nombres, apellidos, comisaria, "", rango, rangoNombre, especialidad, "",
                supervisor, null, estado, actual == null ? 0 : actual.casosActivos());
    }

    private String formularioSeguro(SesionUsuario u, Oficial actual, FormOficial f, String aviso, Model m) {
        return formulario(u, actual, f, Map.of(), aviso, m);
    }

    /** Datos del panel lateral al editar: reglas que le afectan hoy. */
    private void contexto(Oficial actual, Model m) throws SQLException {
        m.addAttribute("tope", AnalisisAdmin.TOPE_CASOS);
        if (actual == null) {
            return;
        }
        m.addAttribute("rangoTexto", etiquetas.rango(actual.rango()));
        m.addAttribute("especialidadTexto", etiquetas.especialidad(actual.especialidad()));
        m.addAttribute("supervisorTexto", actual.supervisor() == null || actual.supervisor().isBlank()
                ? "Sin supervisor" : actual.supervisor());
        m.addAttribute("detective", "INVESTIGATION".equals(actual.especialidad()) && !"COMMANDER".equals(actual.rango()));
        m.addAttribute("soloComisario", "COMMANDER".equals(actual.rango()) && "ACTIVE".equals(actual.estado())
                && repo.comisariosActivos(actual.comisariaId(), actual.id()) == 0);
        m.addAttribute("aCargo", nomina.datos().oficiales().stream()
                .filter(o -> o.supervisorId() != null && o.supervisorId() == actual.id()).count());
    }

    private String formulario(SesionUsuario u, Oficial actual, FormOficial f, Map<String, String> errores, String aviso, Model m) {
        m.addAttribute("u", u);
        m.addAttribute("f", f);
        m.addAttribute("actual", actual);
        m.addAttribute("errores", errores);
        m.addAttribute("aviso", aviso);
        try {
            opciones(m);
            Long comisaria = largoSeguro(f.comisariaId());
            m.addAttribute("supervisores", comisaria == null ? List.of() : repo.supervisores(comisaria, etiquetas::rango));
            contexto(actual, m);
        } catch (SQLException e) {
            log.warn("No se pudieron cargar las listas del formulario (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("aviso", AdminCatalogosController.MSG_BD);
            m.addAttribute("comisarias", List.of());
            m.addAttribute("rangos", List.of());
            m.addAttribute("especialidades", List.of());
            m.addAttribute("supervisores", List.of());
        }
        return "admin-oficial-form";
    }

    private void opciones(Model m) throws SQLException {
        m.addAttribute("comisarias", repo.opcionesComisarias());
        List<Opcion> rangos = new ArrayList<>();
        for (Item r : repo.catalogo(Catalogo.RANGOS)) rangos.add(new Opcion(r.id(), etiquetas.rango(r.nombre())));
        List<Opcion> esp = new ArrayList<>();
        for (Item e : repo.catalogo(Catalogo.ESPECIALIDADES)) esp.add(new Opcion(e.id(), etiquetas.especialidad(e.nombre())));
        m.addAttribute("rangos", rangos);
        m.addAttribute("especialidades", esp);
    }

    // ---- utilidades ---------------------------------------------------------------------------------------------------------
    private static String limpio(String s) { return s == null ? "" : s.trim(); }
    private static String nz(String s) { return s == null ? "" : s; }

    private static Long largo(String s) {
        return largoSeguro(s);
    }

    private static Long largoSeguro(String s) {
        try {
            return s == null || s.isBlank() ? null : Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long idDe(String texto, List<Long> permitidos) {
        Long v = largoSeguro(texto);
        return v != null && permitidos.contains(v) ? v : null;
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
