package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.LinkedHashMap;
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
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Division;
import pe.edu.unmsm.sigdae.admin.Datos.Pagina;
import pe.edu.unmsm.sigdae.admin.Datos.Sector;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/**
 * Geografia: listar comisarias y sectores, crear y editar comisarias, y editar sectores (nombre, descripcion y
 * comisaria). El contorno de un sector no se toca ni se crea desde aqui: el paquete recibe SDO_GEOMETRY, no GeoJSON.
 */
@Controller
public class AdminGeografiaController {

    private static final Logger log = LoggerFactory.getLogger(AdminGeografiaController.class);
    private static final int TAMANO = 25;

    public record FormComisaria(String divisionId, String nombre, String direccion, String telefono) {
        static FormComisaria vacio() { return new FormComisaria("", "", "", ""); }
        static FormComisaria de(Comisaria c) { return new FormComisaria(String.valueOf(c.divisionId()), c.nombre(), c.direccion(), c.telefono()); }
    }

    public record FormSector(String comisariaId, String nombre, String descripcion) {
        static FormSector de(Sector s) { return new FormSector(String.valueOf(s.comisariaId()), s.nombre(), s.descripcion() == null ? "" : s.descripcion()); }
    }

    private final AdminRepository repo;

    private final PanelAdmin panel;

    public AdminGeografiaController(AdminRepository repo, PanelAdmin panel) {
        this.repo = repo;
        this.panel = panel;
    }

    // ---- lista -------------------------------------------------------------------------------------------------------
    @GetMapping("/admin/geografia")
    public String lista(@RequestParam(defaultValue = "comisarias") String vista, @RequestParam(required = false) String division,
                        @RequestParam(required = false) String comisaria, @RequestParam(required = false) String q,
                        @RequestParam(required = false) String ver,
                        @RequestParam(defaultValue = "1") int pagina, HttpSession s, Model m) {
        boolean sectores = "sectores".equals(vista);
        m.addAttribute("u", sesion(s));
        m.addAttribute("vista", sectores ? "sectores" : "comisarias");
        m.addAttribute("filtros", Map.of("division", nz(division), "comisaria", nz(comisaria), "q", nz(q)));
        try {
            String revision = sectores ? null : titulo(ver);
            m.addAttribute("totalComisarias", panel.datos().comisarias().size());
            m.addAttribute("totalSectores", panel.datos().sectores());
            m.addAttribute("totalDivisiones", panel.datos().divisiones().size());
            m.addAttribute("totalOficiales", panel.datos().oficialesActivos() + panel.datos().oficialesInactivos());
            if (revision != null) {
                PanelAdmin.Panel p = panel.datos();
                List<Comisaria> filas = "sin-sectores".equals(ver) ? p.sinSectores()
                        : "sin-oficiales".equals(ver) ? p.sinOficiales() : p.sinComandante();
                int paginas = Math.max(1, (filas.size() + TAMANO - 1) / TAMANO);
                int actual = Math.min(Math.max(1, pagina), paginas);
                m.addAttribute("ver", ver);
                m.addAttribute("revision", revision);
                m.addAttribute("pag", new Pagina<>(filas.subList((actual - 1) * TAMANO, Math.min(filas.size(), actual * TAMANO)),
                        filas.size(), actual, TAMANO));
                m.addAttribute("divisiones", repo.divisiones());
            } else if (sectores) {
                Pagina<Sector> pag = repo.sectores(largo(comisaria), q, Math.max(1, pagina), TAMANO);
                m.addAttribute("pag", pag);
                m.addAttribute("comisarias", repo.opcionesComisarias());
            } else {
                Pagina<Comisaria> pag = repo.comisarias(largo(division), q, Math.max(1, pagina), TAMANO);
                m.addAttribute("pag", pag);
                m.addAttribute("divisiones", repo.divisiones());
            }
        } catch (SQLException e) {
            log.warn("No se pudo leer la geografía (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", AdminCatalogosController.MSG_BD);
        }
        return "admin-geografia";
    }

    private static String titulo(String ver) {
        return switch (nz(ver)) {
            case "sin-sectores" -> "Comisarías sin sectores";
            case "sin-oficiales" -> "Comisarías sin oficiales";
            case "sin-comandante" -> "Comisarías sin comandante activo";
            default -> null;
        };
    }

    // ---- comisarias ----------------------------------------------------------------------------------------------------
    @GetMapping("/admin/geografia/comisarias/nueva")
    public String nuevaComisaria(HttpSession s, Model m) {
        return formComisaria(sesion(s), null, FormComisaria.vacio(), Map.of(), null, m);
    }

    @GetMapping("/admin/geografia/comisarias/{id}")
    public String editarComisaria(@PathVariable long id, HttpSession s, Model m, RedirectAttributes ra) {
        try {
            Optional<Comisaria> c = repo.comisaria(id);
            if (c.isEmpty()) {
                ra.addFlashAttribute("error", "La comisaría indicada ya no existe.");
                return "redirect:/admin/geografia";
            }
            return formComisaria(sesion(s), c.get(), FormComisaria.de(c.get()), Map.of(), null, m);
        } catch (SQLException e) {
            fallo(e, ra);
            return "redirect:/admin/geografia";
        }
    }

    @PostMapping("/admin/geografia/comisarias/nueva")
    public String crearComisaria(@ModelAttribute FormComisaria f, HttpSession s, Model m, RedirectAttributes ra) {
        return guardarComisaria(null, f, s, m, ra);
    }

    @PostMapping("/admin/geografia/comisarias/{id}")
    public String actualizarComisaria(@PathVariable long id, @ModelAttribute FormComisaria f, HttpSession s, Model m, RedirectAttributes ra) {
        return guardarComisaria(id, f, s, m, ra);
    }

    private String guardarComisaria(Long id, FormComisaria f, HttpSession s, Model m, RedirectAttributes ra) {
        SesionUsuario u = sesion(s);
        Comisaria actual = null;
        try {
            if (id != null) {
                Optional<Comisaria> c = repo.comisaria(id);
                if (c.isEmpty()) {
                    ra.addFlashAttribute("error", "La comisaría indicada ya no existe.");
                    return "redirect:/admin/geografia";
                }
                actual = c.get();
            }
            Map<String, String> errores = new LinkedHashMap<>();
            Long division = idDe(f.divisionId(), repo.divisiones().stream().map(Division::id).toList());
            String nombre = limpio(f.nombre()), direccion = limpio(f.direccion()), telefono = limpio(f.telefono());
            if (division == null) errores.put("divisionId", "Elija la división policial.");
            if (nombre.isEmpty() || nombre.length() > 100) errores.put("nombre", "Escriba el nombre (hasta 100 caracteres).");
            if (direccion.isEmpty() || direccion.length() > 120) errores.put("direccion", "Escriba la dirección (hasta 120 caracteres).");
            if (!telefono.matches("[0-9+() -]{5,15}")) errores.put("telefono", "Escriba un teléfono válido (5 a 15 dígitos, espacios o + - ( ) ).");
            if (!errores.isEmpty()) {
                return formComisaria(u, actual, f, errores, "Revise los campos marcados.", m);
            }
            if (id == null) {
                repo.crearComisaria(division, nombre, direccion, telefono);
                ra.addFlashAttribute("exito", "Se creó la comisaría «" + nombre + "».");
            } else {
                repo.editarComisaria(id, division, nombre, direccion, telefono);
                ra.addFlashAttribute("exito", "Se guardaron los cambios de la comisaría «" + nombre + "».");
            }
            return "redirect:/admin/geografia?q=" + java.net.URLEncoder.encode(nombre, java.nio.charset.StandardCharsets.UTF_8);
        } catch (AdminException e) {
            return formComisaria(u, actual, f, Map.of(), e.getMessage(), m);
        } catch (SQLException e) {
            log.warn("Fallo de base de datos al guardar una comisaría (ORA-{})", String.format("%05d", e.getErrorCode()));
            return formComisaria(u, actual, f, Map.of(), AdminCatalogosController.MSG_BD, m);
        }
    }

    private String formComisaria(SesionUsuario u, Comisaria actual, FormComisaria f, Map<String, String> errores, String aviso, Model m) {
        m.addAttribute("u", u);
        m.addAttribute("f", f);
        m.addAttribute("actual", actual);
        m.addAttribute("errores", errores);
        m.addAttribute("aviso", aviso);
        try {
            m.addAttribute("divisiones", repo.divisiones());
        } catch (SQLException e) {
            log.warn("No se pudieron cargar las divisiones (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("aviso", AdminCatalogosController.MSG_BD);
            m.addAttribute("divisiones", List.of());
        }
        return "admin-comisaria-form";
    }

    // ---- sectores ------------------------------------------------------------------------------------------------------
    @GetMapping("/admin/geografia/sectores/{id}")
    public String editarSector(@PathVariable long id, HttpSession s, Model m, RedirectAttributes ra) {
        try {
            Optional<Sector> sec = repo.sector(id);
            if (sec.isEmpty()) {
                ra.addFlashAttribute("error", "El sector indicado ya no existe.");
                return "redirect:/admin/geografia?vista=sectores";
            }
            return formSector(sesion(s), sec.get(), FormSector.de(sec.get()), Map.of(), null, m);
        } catch (SQLException e) {
            fallo(e, ra);
            return "redirect:/admin/geografia?vista=sectores";
        }
    }

    @PostMapping("/admin/geografia/sectores/{id}")
    public String guardarSector(@PathVariable long id, @ModelAttribute FormSector f, HttpSession s, Model m, RedirectAttributes ra) {
        SesionUsuario u = sesion(s);
        Sector actual = null;
        try {
            Optional<Sector> sec = repo.sector(id);
            if (sec.isEmpty()) {
                ra.addFlashAttribute("error", "El sector indicado ya no existe.");
                return "redirect:/admin/geografia?vista=sectores";
            }
            actual = sec.get();
            Map<String, String> errores = new LinkedHashMap<>();
            Long comisaria = idDe(f.comisariaId(), repo.opcionesComisarias().stream().map(Opcion::id).toList());
            String nombre = limpio(f.nombre()), descripcion = limpio(f.descripcion());
            if (comisaria == null) errores.put("comisariaId", "Elija la comisaría.");
            if (nombre.isEmpty() || nombre.length() > 100) errores.put("nombre", "Escriba el nombre (hasta 100 caracteres).");
            if (descripcion.length() > 500) errores.put("descripcion", "La descripción admite hasta 500 caracteres.");
            if (comisaria != null && comisaria != actual.comisariaId() && actual.denuncias() > 0) {
                errores.put("comisariaId", "El sector tiene " + actual.denuncias() + " denuncias: no se puede pasar a otra comisaría, "
                        + "porque esas denuncias quedarían en la comisaría anterior.");
            }
            if (!errores.isEmpty()) {
                return formSector(u, actual, f, errores, "Revise los campos marcados.", m);
            }
            repo.editarSector(id, comisaria, nombre, descripcion.isEmpty() ? null : descripcion);
            ra.addFlashAttribute("exito", "Se guardaron los cambios del sector «" + nombre + "».");
            return "redirect:/admin/geografia?vista=sectores&q=" + java.net.URLEncoder.encode(nombre, java.nio.charset.StandardCharsets.UTF_8);
        } catch (AdminException e) {
            return formSector(u, actual, f, Map.of(), e.getMessage(), m);
        } catch (SQLException e) {
            log.warn("Fallo de base de datos al guardar un sector (ORA-{})", String.format("%05d", e.getErrorCode()));
            return formSector(u, actual, f, Map.of(), AdminCatalogosController.MSG_BD, m);
        }
    }

    private String formSector(SesionUsuario u, Sector actual, FormSector f, Map<String, String> errores, String aviso, Model m) {
        m.addAttribute("u", u);
        m.addAttribute("f", f);
        m.addAttribute("actual", actual);
        m.addAttribute("errores", errores);
        m.addAttribute("aviso", aviso);
        try {
            m.addAttribute("comisarias", repo.opcionesComisarias());
        } catch (SQLException e) {
            log.warn("No se pudieron cargar las comisarías (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("aviso", AdminCatalogosController.MSG_BD);
            m.addAttribute("comisarias", List.of());
        }
        return "admin-sector-form";
    }

    // ---- utilidades -------------------------------------------------------------------------------------------------------
    private static void fallo(SQLException e, RedirectAttributes ra) {
        log.warn("Fallo de base de datos en geografía (ORA-{})", String.format("%05d", e.getErrorCode()));
        ra.addFlashAttribute("error", AdminCatalogosController.MSG_BD);
    }

    private static String limpio(String s) { return s == null ? "" : s.trim(); }
    private static String nz(String s) { return s == null ? "" : s; }

    private static Long largo(String s) {
        try {
            return s == null || s.isBlank() ? null : Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long idDe(String texto, List<Long> permitidos) {
        Long v = largo(texto);
        return v != null && permitidos.contains(v) ? v : null;
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
