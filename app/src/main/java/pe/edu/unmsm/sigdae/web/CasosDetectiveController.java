package pe.edu.unmsm.sigdae.web;

import pe.edu.unmsm.sigdae.inbox.IntervencionRepository;
import pe.edu.unmsm.sigdae.inbox.Intervencion;
import pe.edu.unmsm.sigdae.inbox.Prioridad;
import java.time.LocalDateTime;
import java.text.Normalizer;
import java.util.Locale;
import pe.edu.unmsm.sigdae.inbox.Caso;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.AccionException;
import pe.edu.unmsm.sigdae.inbox.AccionesRepository;
import pe.edu.unmsm.sigdae.inbox.Detalle;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository.Alcance;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.PaginaCasos;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.Solicitud;

/**
 * Bandeja «Mis casos» del detective, el detalle de cada caso y sus acciones: registrar avance y solicitar el
 * archivo o la derivacion a Fiscalia (la autorizacion final es del comisario). Solo ve los casos de los que es
 * detective principal; cualquier otro recibe 403.
 */
@Controller
public class CasosDetectiveController {

    private static final Logger log = LoggerFactory.getLogger(CasosDetectiveController.class);
    private static final int TAMANO = 25;
    private static final List<String> FILTROS = List.of("ACTIVE", "UNDER_INVESTIGATION", "REFERRED_TO_PROSECUTOR",
            "INTERVENTION_SCHEDULED", "CLOSED");
    static final int AVANCE_MIN = 5, AVANCE_MAX = 280;
    static final int ARCHIVO_MIN = 5, ARCHIVO_MAX = 270;
    static final int INFORME_MIN = 10, INFORME_MAX = 500;

    public record Etapa(String clave, String texto, int total, boolean activa) { }

    private final SeguimientoRepository seguimiento;
    private final DetalleRepository detalles;
    private final AccionesRepository acciones;
    private final Etiquetas etiquetas;

    private final CasosDelDetective casos;
    private final IntervencionRepository intervencionRepo;

    public CasosDetectiveController(SeguimientoRepository seguimiento, DetalleRepository detalles,
                                    AccionesRepository acciones, Etiquetas etiquetas, CasosDelDetective casos,
                                    IntervencionRepository intervencionRepo) {
        this.intervencionRepo = intervencionRepo;
        this.casos = casos;
        this.seguimiento = seguimiento;
        this.detalles = detalles;
        this.acciones = acciones;
        this.etiquetas = etiquetas;
    }

    // ---- Mis casos --------------------------------------------------------------------------------------
    @GetMapping("/detective")
    public String misCasos(HttpSession s, Model m, @RequestParam(required = false) String estado,
                           @RequestParam(required = false) String q, @RequestParam(required = false) String modalidad,
                           @RequestParam(defaultValue = "1") int pagina) {
        SesionUsuario u = sesion(s);
        // «Cerrados» junta Resuelta y Archivada (también los enlaces antiguos a cada una)
        String pedido = "RESOLVED".equals(estado) || "ARCHIVED".equals(estado) ? "CLOSED" : estado;
        String filtro = pedido != null && FILTROS.contains(pedido) ? pedido : "ACTIVE";
        String texto = q == null ? "" : q.trim();
        String mod = modalidad == null || modalidad.isBlank() ? null : modalidad;
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("filtro", filtro);
        m.addAttribute("q", texto);
        m.addAttribute("modalidadSel", mod);
        try {
            List<Caso> todos = casos.todos(u);
            m.addAttribute("etapas", etapas(todos, filtro));
            String buscado = plano(texto);
            List<Caso> filtrados = todos.stream().filter(k -> enFiltro(k.estado(), filtro))
                    .filter(k -> mod == null || mod.equals(k.modalidad()))
                    .filter(k -> buscado.isEmpty() || plano(textoDe(k)).contains(buscado))
                    .toList();
            int paginas = Math.max(1, (filtrados.size() + TAMANO - 1) / TAMANO);
            int actual = Math.min(Math.max(1, pagina), paginas);
            int desde = (actual - 1) * TAMANO;
            List<Caso> visibles = filtrados.subList(desde, Math.min(desde + TAMANO, filtrados.size()));
            m.addAttribute("fichas", casos.fichas(u, visibles));
            m.addAttribute("total", filtrados.size());
            m.addAttribute("desde", filtrados.isEmpty() ? 0 : desde + 1);
            m.addAttribute("hasta", desde + visibles.size());
            m.addAttribute("pagina", actual);
            m.addAttribute("paginas", paginas);
            // solo las modalidades que el detective tiene
            Map<String, String> modalidades = new java.util.TreeMap<>();
            todos.forEach(k -> modalidades.put(etiquetas.modalidad(k.modalidad()).texto(), k.modalidad()));
            m.addAttribute("modalidades", modalidades);
            m.addAttribute("carga", seguimiento.carga(u.rol(), u.oficialId()));
        } catch (SQLException e) {
            log.warn("No se pudo cargar «Mis casos» (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", DenunciaController.MSG_BD);
        }
        return "casos-detective";
    }

    // ---- Intervenciones (solo lectura) ----------------------------------------------------------------------
    /** Una sección de la página; {@code vacio} es lo que se lee si no tiene filas. */
    public record Seccion(String clave, String titulo, String icono, List<Intervencion> filas, String vacio) { }

    @GetMapping("/detective/intervenciones")
    public String intervenciones(HttpSession s, Model m) {
        SesionUsuario u = sesion(s);
        m.addAttribute("u", u);
        var mias = intervencionRepo.mias(u.rol(), u.oficialId());
        if (mias.isEmpty()) {
            return "intervenciones";
        }
        try {
            m.addAttribute("casos", casos.todos(u).stream().collect(java.util.stream.Collectors.toMap(Caso::id, k -> k)));
            m.addAttribute("secciones", secciones(mias.get()));
            m.addAttribute("hoy", java.time.LocalDate.now(Relativo.LIMA));
        } catch (SQLException e) {
            log.warn("No se pudo cargar «Intervenciones» (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", DenunciaController.MSG_BD);
        }
        return "intervenciones";
    }

    /** Próximas, pendientes de resultado y realizadas; sin próximas, las pendientes de resultado van primero. */
    static List<Seccion> secciones(List<Intervencion> todas) {
        java.util.Comparator<Intervencion> reciente = java.util.Comparator.comparing(Intervencion::fecha).reversed();
        Seccion proximas = new Seccion("prox", "Próximas", "calendar-clock", Intervencion.proximas(todas),
                "No hay intervenciones programadas a futuro.");
        Seccion pendientes = new Seccion("pend", "Pendientes de resultado", "clock-alert",
                todas.stream().filter(Intervencion::pendiente).sorted(reciente).toList(),
                "Ninguna intervención pasada está sin resultado.");
        Seccion hechas = new Seccion("hech", "Realizadas", "circle-check",
                todas.stream().filter(Intervencion::realizada).sorted(reciente).toList(),
                "Todavía no hay intervenciones con resultado.");
        return proximas.filas().isEmpty() ? List.of(pendientes, proximas, hechas) : List.of(proximas, pendientes, hechas);
    }

    private static boolean enFiltro(String estado, String filtro) {
        return switch (filtro) {
            case "ACTIVE" -> CasosDelDetective.activo(estado);
            case "CLOSED" -> !CasosDelDetective.activo(estado);
            default -> filtro.equals(estado);
        };
    }

    private static List<Etapa> etapas(List<Caso> todos, String filtro) {
        Map<String, String> textos = new java.util.LinkedHashMap<>();
        textos.put("ACTIVE", "Activos");
        textos.put("UNDER_INVESTIGATION", "En investigación");
        textos.put("REFERRED_TO_PROSECUTOR", "Derivadas a fiscalía");
        textos.put("INTERVENTION_SCHEDULED", "Intervención programada");
        textos.put("CLOSED", "Cerrados");
        return textos.entrySet().stream().map(e -> new Etapa(e.getKey(), e.getValue(),
                (int) todos.stream().filter(k -> enFiltro(k.estado(), e.getKey())).count(), e.getKey().equals(filtro))).toList();
    }

    /** Lo que busca la caja: número, lugar, sector, modalidad y el nombre solo si no es reservado ni anónimo. */
    private String textoDe(Caso k) {
        String nombre = "PROTECTED".equals(k.denunciante()) || "ANONYMOUS".equals(k.denunciante()) ? "" : k.denunciante();
        return k.id() + "-" + k.anio() + " " + k.direccion() + " " + k.sector() + " "
                + etiquetas.modalidad(k.modalidad()).texto() + " " + nombre;
    }

    private static String plano(String t) {
        return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    // ---- Cajón del caso y ventanas de las acciones (fragmentos que pide capas.js) ---------------------------
    @GetMapping("/detective/denuncia/{id}/cajon")
    public String cajon(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        try {
            Optional<Detalle> d = propio(u, id);
            if (d.isEmpty()) {
                res.setStatus(HttpServletResponse.SC_NOT_FOUND);
                m.addAttribute("sinAcceso", true);
                m.addAttribute("id", id);
                return "fragments/cajon-detective :: cuerpo";
            }
            List<Solicitud> solicitudes = seguimiento.solicitudes(u.rol(), u.oficialId(), id);
            m.addAttribute("d", d.get());
            m.addAttribute("intervenciones", intervencionRepo.mias(u.rol(), u.oficialId()).orElse(List.of()).stream()
                    .filter(i -> i.denunciaId() == id).toList());
            m.addAttribute("prioridad", Prioridad.de(d.get().estado(), d.get().registrada(), d.get().monto(), d.get().moneda(),
                    LocalDateTime.now(Relativo.LIMA)));
            m.addAttribute("lineaTiempo", etiquetas.lineaTiempo(detalles.cronologiaCaso(u.rol(), u.oficialId(), id)));
            m.addAttribute("solicitudes", solicitudes);
            m.addAttribute("acciones", String.join(",", CasosDelDetective.acciones(d.get().estado(),
                    solicitudes.stream().anyMatch(Solicitud::pendiente))));
            // El mapa solo si el caso es de su comisaría: los nombres de sector se repiten entre comisarías.
            var punto = casos.puntos(u).get(id);
            if (punto != null) {
                String sector = casos.sectores(u).stream().filter(x -> x.nombre().equals(d.get().sector()))
                        .map(x -> x.geojson()).findFirst().orElse("");
                m.addAttribute("mapaJson", casos.json(Map.of("sector", sector == null ? "" : sector, "lat", punto.lat(),
                        "lon", punto.lon(), "hayPunto", true, "nombre", d.get().sector())));
            }
        } catch (SQLException e) {
            log.warn("No se pudo cargar el cajon del caso {} (ORA-{})", id, String.format("%05d", e.getErrorCode()));
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            m.addAttribute("falloBd", true);
            m.addAttribute("id", id);
        }
        return "fragments/cajon-detective :: cuerpo";
    }

    @GetMapping("/detective/denuncia/{id}/accion/{tipo}")
    public String ventana(@PathVariable long id, @PathVariable String tipo, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        m.addAttribute("id", id);
        try {
            Optional<Detalle> d = propio(u, id);
            boolean disponible = d.isPresent() && CasosDelDetective.acciones(d.get().estado(),
                    seguimiento.solicitudes(u.rol(), u.oficialId(), id).stream().anyMatch(Solicitud::pendiente)).contains(tipo);
            if (disponible) {
                m.addAttribute("tipo", tipo);
            } else {
                res.setStatus(HttpServletResponse.SC_NOT_FOUND);
            }
        } catch (SQLException e) {
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        }
        return "fragments/cajon-detective :: modal";
    }

    private Optional<Detalle> propio(SesionUsuario u, long id) throws SQLException {
        return detalles.alcanceCaso(u.rol(), u.oficialId(), id) == Alcance.PROPIA
                ? detalles.detalleCaso(u.rol(), u.oficialId(), id) : Optional.empty();
    }

    // ---- Detalle del caso ---------------------------------------------------------------------------------
    @GetMapping("/detective/denuncia/{id}")
    public String ver(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        try {
            return mostrar(u, id, m, res);
        } catch (SQLException e) {
            log.warn("No se pudo cargar el caso (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("u", u);
            m.addAttribute("base", u.rol().ruta());
            m.addAttribute("bloqueo", DenunciaController.MSG_BD);
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return "denuncia-detalle";
        }
    }

    private String mostrar(SesionUsuario u, long id, Model m, HttpServletResponse res) throws SQLException {
        Alcance alcance = detalles.alcanceCaso(u.rol(), u.oficialId(), id);
        Optional<Detalle> d = alcance == Alcance.PROPIA ? detalles.detalleCaso(u.rol(), u.oficialId(), id) : Optional.empty();
        if (d.isEmpty()) {
            return Bloqueo.aplicar(u, "denuncia", id, alcance == Alcance.PROPIA ? Alcance.NO_EXISTE : alcance, true, m, res);
        }
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("d", d.get());
        m.addAttribute("lineaTiempo", etiquetas.lineaTiempo(detalles.cronologiaCaso(u.rol(), u.oficialId(), id)));
        List<Solicitud> solicitudes = seguimiento.solicitudes(u.rol(), u.oficialId(), id);
        m.addAttribute("solicitudes", solicitudes);
        m.addAttribute("hayPendiente", solicitudes.stream().anyMatch(Solicitud::pendiente));
        return "denuncia-detalle";
    }

    // ---- Acciones del detective -----------------------------------------------------------------------------
    @PostMapping("/detective/denuncia/{id}/avance")
    public String avance(@PathVariable long id, @RequestParam(defaultValue = "") String nota, @RequestParam(required = false) String volver, HttpSession s, Model m,
                         HttpServletResponse res, RedirectAttributes ra) {
        String texto = nota.trim();
        ra.addFlashAttribute("avancePrevio", nota);
        return accion(id, volver, s, m, res, ra, (u, d) -> {
            validarLargo(texto, AVANCE_MIN, AVANCE_MAX, "el avance");
            acciones.registrarAvance(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("avancePrevio");
            return "El avance quedó registrado en el historial del caso " + id + "-" + d.anio() + ".";
        });
    }

    @PostMapping("/detective/denuncia/{id}/archivo")
    public String archivo(@PathVariable long id, @RequestParam(defaultValue = "") String motivo, @RequestParam(required = false) String volver, HttpSession s, Model m,
                          HttpServletResponse res, RedirectAttributes ra) {
        String texto = motivo.trim();
        ra.addFlashAttribute("archivoPrevio", motivo);
        return accion(id, volver, s, m, res, ra, (u, d) -> {
            if (!"UNDER_INVESTIGATION".equals(d.estado())) {
                throw new AccionException("Solo se puede pedir el archivo de un caso en investigación.");
            }
            validarLargo(texto, ARCHIVO_MIN, ARCHIVO_MAX, "el motivo del archivo");
            acciones.solicitarArchivo(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("archivoPrevio");
            return "La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en investigación.";
        });
    }

    @PostMapping("/detective/denuncia/{id}/derivacion")
    public String derivacion(@PathVariable long id, @RequestParam(defaultValue = "") String informe, @RequestParam(required = false) String volver, HttpSession s,
                             Model m, HttpServletResponse res, RedirectAttributes ra) {
        String texto = informe.trim();
        ra.addFlashAttribute("informePrevio", informe);
        return accion(id, volver, s, m, res, ra, (u, d) -> {
            if (!"INTERVENTION_SCHEDULED".equals(d.estado())) {
                throw new AccionException("Solo se puede pedir la derivación a Fiscalía cuando el caso tiene una intervención programada.");
            }
            validarLargo(texto, INFORME_MIN, INFORME_MAX, "el informe");
            acciones.solicitarDerivacion(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("informePrevio");
            return "La solicitud de derivación a Fiscalía quedó registrada. El comisario debe autorizarla y elegir la fiscalía.";
        });
    }

    private static void validarLargo(String texto, int min, int max, String que) throws AccionException {
        if (texto.length() < min) {
            throw new AccionException("Escriba " + que + " (mínimo " + min + " caracteres).");
        }
        if (texto.length() > max) {
            throw new AccionException("Escriba " + que + " con " + max + " caracteres como máximo.");
        }
    }

    @FunctionalInterface
    private interface Accion {
        String ejecutar(SesionUsuario u, Detalle d) throws SQLException, AccionException;
    }

    private String accion(long id, String volver, HttpSession s, Model m, HttpServletResponse res, RedirectAttributes ra,
                          Accion a) {
        SesionUsuario u = sesion(s);
        try {
            Alcance alcance = detalles.alcanceCaso(u.rol(), u.oficialId(), id);
            Optional<Detalle> d = alcance == Alcance.PROPIA ? detalles.detalleCaso(u.rol(), u.oficialId(), id) : Optional.empty();
            if (d.isEmpty()) {
                return Bloqueo.aplicar(u, "denuncia", id, alcance == Alcance.PROPIA ? Alcance.NO_EXISTE : alcance, true, m, res);
            }
            try {
                ra.addFlashAttribute("exito", a.ejecutar(u, d.get()));
            } catch (AccionException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        } catch (SQLException e) {
            log.warn("Fallo de base de datos en una accion del detective (ORA-{})", String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", DenunciaController.MSG_BD);
        }
        return "inicio".equals(volver) ? "redirect:/detective/inicio"
                : "casos".equals(volver) ? "redirect:/detective" : "redirect:/detective/denuncia/" + id;
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
