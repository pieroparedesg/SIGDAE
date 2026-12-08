package pe.edu.unmsm.sigdae.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.time.LocalDateTime;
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
import pe.edu.unmsm.sigdae.inbox.Evento;
import pe.edu.unmsm.sigdae.inbox.RegistroRepository;
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;

/**
 * Mesa de denuncias: bandeja con buscador y filtros, cajon lateral de detalle y correccion de las observadas.
 * Los datos salen de pkg_ui_query (script 37) y la correccion de pkg_ui_workflow (script 38).
 */
@Controller
public class MesaController {

    private static final Logger log = LoggerFactory.getLogger(MesaController.class);
    private static final int TAMANO = 25;
    static final String MSG_BD = "No se pudieron cargar las denuncias en este momento. Intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).";

    /** Una pestana de la bandeja: {@code clave} vacia = todas; {@code accion} marca la que pide corregir. */
    public record Pestana(String clave, String texto, int total, boolean activa, boolean accion) { }

    /** Un paso de la linea de tiempo del caso del cajon. */
    public record Paso(String clase, String icono, String titulo, String detalle) { }

    private final UiQueryRepository uiq;
    private final DetalleRepository detalles;
    private final AccionesRepository acciones;
    private final RegistroRepository registro;
    private final Relativo relativo;
    private final ObjectMapper json;
    private final pe.edu.unmsm.sigdae.inbox.IntervencionRepository intervencionRepo;

    public MesaController(UiQueryRepository uiq, DetalleRepository detalles, AccionesRepository acciones,
                          RegistroRepository registro, Relativo relativo, ObjectMapper json,
                          pe.edu.unmsm.sigdae.inbox.IntervencionRepository intervencionRepo) {
        this.intervencionRepo = intervencionRepo;
        this.uiq = uiq;
        this.detalles = detalles;
        this.acciones = acciones;
        this.registro = registro;
        this.relativo = relativo;
        this.json = json;
    }

    // ---- bandeja ----------------------------------------------------------------------------------------
    @GetMapping("/mesa")
    public String bandeja(HttpSession s, Model m, @RequestParam(required = false) String estado,
                          @RequestParam(required = false) String q, @RequestParam(required = false) Long modalidad,
                          @RequestParam(defaultValue = "1") int pagina) {
        SesionUsuario u = sesion(s);
        String filtro = normalizar(estado);
        String texto = q == null ? "" : q.trim();
        m.addAttribute("u", u);
        m.addAttribute("filtro", filtro);
        m.addAttribute("q", texto);
        m.addAttribute("modalidadSel", modalidad);
        try {
            Map<String, Integer> c = uiq.conteos(u.rol(), u.oficialId());
            int todas = c.entrySet().stream().filter(e -> !esVirtual(e.getKey())).mapToInt(Map.Entry::getValue).sum();
            int obs = c.getOrDefault("OBSERVED", 0);
            m.addAttribute("pestanas", List.of(
                    new Pestana("", "Todas", todas, filtro.isEmpty(), false),
                    new Pestana("OBSERVED", "Observadas", obs, "OBSERVED".equals(filtro), obs > 0),
                    new Pestana("WAITING_VALIDATION", "Esperan validación", c.getOrDefault("WAITING_VALIDATION", 0),
                            "WAITING_VALIDATION".equals(filtro), false),
                    new Pestana("IN_PROGRESS", "En trámite", c.getOrDefault("IN_PROGRESS", 0),
                            "IN_PROGRESS".equals(filtro), false)));
            m.addAttribute("modalidades", registro.modalidades(u.rol()));
            UiQueryRepository.Pagina pag = uiq.buscar(u.rol(), u.oficialId(), filtro.isEmpty() ? null : filtro, texto, modalidad,
                    Math.max(1, pagina), TAMANO);
            if (pag.filas().isEmpty() && pag.pagina() > 1) {
                return "redirect:/mesa";
            }
            m.addAttribute("pag", pag);
        } catch (SQLException e) {
            log.warn("No se pudo cargar la bandeja de la mesa (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", MSG_BD);
        }
        return "mesa-bandeja";
    }

    private static boolean esVirtual(String k) {
        return "OBSERVED".equals(k) || "WAITING_VALIDATION".equals(k) || "IN_PROGRESS".equals(k);
    }

    /** Acepta las pestanas y, por enlaces antiguos, un estado del catalogo («REGISTERED» = esperan validacion). */
    private static String normalizar(String estado) {
        if (estado == null || estado.isBlank()) return "";
        return switch (estado) {
            case "OBSERVED", "WAITING_VALIDATION", "IN_PROGRESS", "VALIDATED_BY_STATION", "UNDER_INVESTIGATION",
                 "INTERVENTION_SCHEDULED", "REFERRED_TO_PROSECUTOR", "RESOLVED", "ARCHIVED" -> estado;
            case "REGISTERED" -> "WAITING_VALIDATION";
            default -> "";
        };
    }

    // ---- detalle ----------------------------------------------------------------------------------------
    /** El detalle de la mesa vive en el cajon: esta ruta lleva a la fila de la denuncia, sin abrirlo sola. */
    @GetMapping("/mesa/denuncia/{id}")
    public String detalle(@PathVariable long id) {
        return "redirect:/mesa?q=" + id;
    }

    @GetMapping({"/mesa/denuncia/{id}/cajon", "/comisario/denuncia/{id}/cajon"})
    public String cajon(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        try {
            if (detalles.alcance(u.rol(), u.oficialId(), id) != Alcance.PROPIA) {
                res.setStatus(HttpServletResponse.SC_NOT_FOUND);
                m.addAttribute("sinAcceso", true);
                m.addAttribute("id", id);
                return "fragments/cajon-mesa :: cuerpo";
            }
            Optional<Detalle> d = detalles.detalle(u.rol(), u.oficialId(), id);
            Optional<UiQueryRepository.Fila> f = uiq.buscar(u.rol(), u.oficialId(), null, String.valueOf(id), null, 1, 10)
                    .filas().stream().filter(x -> x.id() == id).findFirst();
            if (d.isEmpty() || f.isEmpty()) {
                res.setStatus(HttpServletResponse.SC_NOT_FOUND);
                m.addAttribute("sinAcceso", true);
                m.addAttribute("id", id);
                return "fragments/cajon-mesa :: cuerpo";
            }
            List<Evento> eventos = detalles.cronologia(u.rol(), u.oficialId(), id);
            m.addAttribute("u", u);
            m.addAttribute("d", d.get());
            m.addAttribute("f", f.get());
            m.addAttribute("pasos", pasos(f.get(), d.get(), eventos, u));
            if (u.rol() == pe.edu.unmsm.sigdae.auth.Rol.COMISARIO) {
                m.addAttribute("decision", BandejaController.decision(f.get()));
                m.addAttribute("intervenciones", intervencionRepo.deCaso(u.rol(), u.oficialId(), id));
            }
            mapaDelCaso(u, f.get(), id, m);
        } catch (SQLException e) {
            log.warn("No se pudo cargar el cajon de la denuncia {} (ORA-{})", id, String.format("%05d", e.getErrorCode()));
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            m.addAttribute("falloBd", true);
            m.addAttribute("id", id);
        }
        return "fragments/cajon-mesa :: cuerpo";
    }

    /** Modal «Corregir denuncia» (se pide por fetch tanto desde la fila como desde el cajon). */
    @GetMapping("/mesa/denuncia/{id}/corregir")
    public String formularioCorregir(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        try {
            Optional<UiQueryRepository.Fila> f = detalles.alcance(u.rol(), u.oficialId(), id) == Alcance.PROPIA
                    ? uiq.buscar(u.rol(), u.oficialId(), null, String.valueOf(id), null, 1, 10).filas().stream()
                            .filter(x -> x.id() == id).findFirst()
                    : Optional.empty();
            if (f.isEmpty()) {
                res.setStatus(HttpServletResponse.SC_NOT_FOUND);
                m.addAttribute("sinAcceso", true);
                m.addAttribute("id", id);
            } else {
                m.addAttribute("f", f.get());
                m.addAttribute("id", id);
            }
        } catch (SQLException e) {
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            m.addAttribute("falloBd", true);
            m.addAttribute("id", id);
        }
        return "fragments/cajon-mesa :: modalCorregir";
    }

    @PostMapping("/mesa/denuncia/{id}/corregir")
    public String corregir(@PathVariable long id, @RequestParam(defaultValue = "") String direccion,
                           @RequestParam(defaultValue = "") String aclaracion, HttpSession s, RedirectAttributes ra) {
        SesionUsuario u = sesion(s);
        try {
            if (detalles.alcance(u.rol(), u.oficialId(), id) != Alcance.PROPIA) {
                ra.addFlashAttribute("error", "La denuncia N.° " + id + " no es de su comisaría o no existe.");
                return "redirect:/mesa";
            }
            String dir = direccion.trim();
            String acl = aclaracion.trim();
            if (acl.length() < 5) {
                ra.addFlashAttribute("error", "Escriba la aclaración para el comisario (mínimo 5 caracteres).");
                return "redirect:/mesa?q=" + id;
            }
            if (acl.length() > 280 || dir.length() > 150) {
                ra.addFlashAttribute("error", "La aclaración admite hasta 280 caracteres y la dirección hasta 150.");
                return "redirect:/mesa?q=" + id;
            }
            acciones.corregir(u.rol(), u.oficialId(), id, dir, acl);
            ra.addFlashAttribute("exito", "La denuncia N.° " + id + " volvió a la bandeja del comisario para su validación.");
            return "redirect:/mesa";
        } catch (AccionException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return "redirect:/mesa?q=" + id;
        } catch (SQLException e) {
            log.warn("No se pudo corregir la denuncia {} (ORA-{})", id, String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", "No se pudo corregir la denuncia en este momento. No se modificó nada: intente nuevamente.");
            return "redirect:/mesa?q=" + id;
        }
    }

    // ---- piezas del cajon ----------------------------------------------------------------------------------
    /** Linea de tiempo del caso en 6 etapas, con los datos reales del historial. */
    private List<Paso> pasos(UiQueryRepository.Fila f, Detalle d, List<Evento> eventos, SesionUsuario u) {
        String est = f.estado();
        int idx = switch (est) {
            case "REGISTERED" -> 1;
            case "VALIDATED_BY_STATION" -> 2;
            case "UNDER_INVESTIGATION" -> 3;
            case "INTERVENTION_SCHEDULED" -> 4;
            default -> 5;
        };
        Optional<Evento> validada = eventos.stream().filter(e -> "VALIDATED_BY_STATION".equals(e.estado())).findFirst();
        Optional<Evento> ultimoAvance = eventos.stream().filter(e -> e.motivo() != null && e.motivo().startsWith("Progress: "))
                .reduce((a, b) -> b);
        boolean huboIntervencion = eventos.stream().anyMatch(e -> "INTERVENTION_SCHEDULED".equals(e.estado()));
        LocalDateTime ultima = eventos.isEmpty() ? f.registrada() : eventos.get(eventos.size() - 1).fecha();
        String hace = relativo.hace(ultima).replaceFirst("^hace ", "");
        List<String[]> p = new ArrayList<>();
        p.add(new String[] {"Denuncia registrada", "file-plus", d.registradaPor() + " · " + u.lugar()});
        if (f.observada()) {
            p.add(new String[] {"Observada por el comisario", "circle-alert", f.observacion() == null ? "" : f.observacion()});
        } else if (idx == 1) {
            p.add(new String[] {"Validación del comisario", "badge-check", "En espera " + relativo.hace(ultima)});
        } else {
            p.add(new String[] {"Validada por el comisario", "badge-check",
                    validada.map(e -> e.oficial() + " · " + relativo.hace(e.fecha())).orElse("")});
        }
        if (idx == 2) {
            p.add(new String[] {"Asignación de detective", "user-plus", "Validada " + relativo.hace(ultima) + " · sin detective"});
        } else {
            p.add(new String[] {"Detective principal asignado", "user-check", idx > 2 && d.detective() != null ? d.detective() : "Pendiente"});
        }
        p.add(new String[] {"En investigación", "user-round-search",
                idx == 3 ? ultimoAvance.map(e -> "Último avance " + relativo.hace(e.fecha())).orElse("Diligencias en curso") + " · " + relativo.hace(ultima)
                        : idx > 3 ? "Diligencias realizadas" : "Pendiente"});
        p.add(new String[] {"Intervención", "calendar-clock",
                idx == 4 ? "Programada" : idx > 4 ? (huboIntervencion ? "Realizada" : "Sin intervención") : "Si corresponde"});
        String[] cierre = switch (est) {
            case "REFERRED_TO_PROSECUTOR" -> new String[] {"Derivada a fiscalía", "gavel"};
            case "RESOLVED" -> new String[] {"Caso resuelto", "circle-check"};
            case "ARCHIVED" -> new String[] {"Denuncia archivada", "archive"};
            default -> new String[] {"Cierre: fiscalía, resolución o archivo", "flag"};
        };
        p.add(new String[] {cierre[0], cierre[1], idx == 5 ? relativo.hace(ultima) : "Pendiente"});
        List<Paso> r = new ArrayList<>();
        for (int i = 0; i < p.size(); i++) {
            String clase = i < idx ? "hecho" : i == idx ? (idx == 5 ? "hecho" : "actual") : "pend";
            String icono = "hecho".equals(clase) && i != idx ? "check" : p.get(i)[1];
            r.add(new Paso(clase, icono, p.get(i)[0] + ("actual".equals(clase) ? " (etapa actual)" : ""), p.get(i)[2]));
        }
        return r;
    }

    /** Poligono del sector y punto de la denuncia (latitud y longitud reales) para el mapa pequeno del cajon. */
    private void mapaDelCaso(SesionUsuario u, UiQueryRepository.Fila f, long id, Model m) throws SQLException {
        Optional<UiQueryRepository.SectorGeo> sector = uiq.sectoresGeoJson(u.rol(), u.oficialId()).stream()
                .filter(x -> x.nombre().equals(f.sector())).findFirst();
        Optional<UiQueryRepository.PuntoDenuncia> punto = uiq.puntos(u.rol(), u.oficialId(), 1000).stream()
                .filter(x -> x.id() == id).findFirst();
        if (sector.isPresent() || punto.isPresent()) {
            try {
                m.addAttribute("mapaJson", json.writeValueAsString(Map.of(
                        "sector", sector.map(UiQueryRepository.SectorGeo::geojson).orElse(""),
                        "lat", punto.map(UiQueryRepository.PuntoDenuncia::lat).orElse(0.0),
                        "lon", punto.map(UiQueryRepository.PuntoDenuncia::lon).orElse(0.0),
                        "hayPunto", punto.isPresent(),
                        "nombre", f.sector())));
            } catch (JsonProcessingException e) {
                // sin mapa
            }
        }
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
