package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository;
import pe.edu.unmsm.sigdae.inbox.DetectiveCarga;
import pe.edu.unmsm.sigdae.inbox.RegistroRepository;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;

/**
 * Bandeja «Por atender» del comisario: pestanas, buscador, cajon de detalle y modales de decision.
 * Los datos salen de pkg_ui_query (script 37) y de los paquetes que ya usaban las demas pantallas.
 */
@Controller
public class BandejaController {

    private static final Logger log = LoggerFactory.getLogger(BandejaController.class);
    private static final int TAMANO = 25;
    private static final int DETECTIVES = 8;
    static final String PENDIENTE = "PENDING_ACTION";

    private final UiQueryRepository uiq;
    private final SeguimientoRepository seguimiento;
    private final DetalleRepository detalles;
    private final RegistroRepository registro;

    public BandejaController(UiQueryRepository uiq, SeguimientoRepository seguimiento, DetalleRepository detalles,
                             RegistroRepository registro) {
        this.uiq = uiq;
        this.seguimiento = seguimiento;
        this.detalles = detalles;
        this.registro = registro;
    }

    @GetMapping("/comisario")
    public String bandeja(HttpSession s, Model m, @RequestParam(required = false) String estado,
                          @RequestParam(required = false) String q, @RequestParam(required = false) Long modalidad,
                          @RequestParam(defaultValue = "1") int pagina, @RequestParam(required = false) Long ver) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        String filtro = normalizar(estado);
        String texto = q == null ? "" : q.trim();
        m.addAttribute("u", u);
        m.addAttribute("filtro", filtro);
        m.addAttribute("q", texto);
        m.addAttribute("modalidadSel", modalidad);
        m.addAttribute("ver", ver);
        try {
            Map<String, Integer> c = uiq.conteos(u.rol(), u.oficialId());
            int todas = c.entrySet().stream().filter(e -> !esVirtual(e.getKey())).mapToInt(Map.Entry::getValue).sum();
            int pendientes = uiq.buscar(u.rol(), u.oficialId(), PENDIENTE, null, null, 1, 1).total();
            int solicitudes = seguimiento.pendientes(u.rol(), u.oficialId()).size();
            m.addAttribute("pestanas", List.of(
                    pestana(PENDIENTE, "Todo lo pendiente", pendientes, filtro),
                    pestana("WAITING_VALIDATION", "Por validar", c.getOrDefault("WAITING_VALIDATION", 0), filtro),
                    pestana("VALIDATED_BY_STATION", "Sin detective", c.getOrDefault("VALIDATED_BY_STATION", 0), filtro),
                    pestana("HAS_REQUEST", "Solicitudes del detective", solicitudes, filtro),
                    pestana("UNDER_INVESTIGATION", "En investigación", c.getOrDefault("UNDER_INVESTIGATION", 0), filtro),
                    pestana("", "Todas", todas, filtro)));
            m.addAttribute("modalidades", registro.modalidades(u.rol()));
            UiQueryRepository.Pagina pag = uiq.buscar(u.rol(), u.oficialId(), filtro.isEmpty() ? null : filtro, texto,
                    modalidad, Math.max(1, pagina), TAMANO);
            if (pag.filas().isEmpty() && pag.pagina() > 1) {
                return "redirect:/comisario";
            }
            m.addAttribute("pag", pag);
            // Cajas inferiores: carga de los detectives (los mas cargados) y ultimos movimientos de la comisaria.
            List<DetectiveCarga> detectives = detalles.detectives(u.rol(), u.oficialId()).stream()
                    .sorted(java.util.Comparator.comparingInt(DetectiveCarga::activos).reversed()).toList();
            m.addAttribute("detectivesTotal", detectives.size());
            m.addAttribute("detectives", detectives.subList(0, Math.min(DETECTIVES, detectives.size())));
            m.addAttribute("libro", InicioController.libro(uiq.libro(u.rol(), u.oficialId(), 5)));
        } catch (SQLException e) {
            // Solo el codigo ORA y el rol: nunca el mensaje completo ni datos de conexion.
            log.warn("No se pudo cargar la bandeja del comisario (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", MesaController.MSG_BD);
        }
        return "bandeja";
    }

    /** La pestana «Todas» usa la clave ALL en la URL porque sin parametro se muestra «Todo lo pendiente». */
    private static MesaController.Pestana pestana(String clave, String texto, int total, String filtro) {
        return new MesaController.Pestana(clave.isEmpty() ? "ALL" : clave, texto, total, clave.equals(filtro), false);
    }

    /** Devuelve el estado a pedir a search_inbox: vacio = todas. Acepta enlaces antiguos («REGISTERED»). */
    static String normalizar(String estado) {
        if (estado == null || estado.isBlank()) return PENDIENTE;
        return switch (estado) {
            case "ALL" -> "";
            case "REGISTERED" -> "WAITING_VALIDATION";
            case PENDIENTE, "WAITING_VALIDATION", "OBSERVED", "VALIDATED_BY_STATION", "HAS_REQUEST", "UNDER_INVESTIGATION",
                 "INTERVENTION_SCHEDULED", "REFERRED_TO_PROSECUTOR", "RESOLVED", "ARCHIVED" -> estado;
            default -> PENDIENTE;
        };
    }

    private static boolean esVirtual(String k) {
        return "OBSERVED".equals(k) || "WAITING_VALIDATION".equals(k) || "IN_PROGRESS".equals(k);
    }

    /** La decision que el comisario tiene pendiente sobre una fila, o nulo si no le toca decidir. */
    public static String decision(UiQueryRepository.Fila f) {
        if (f.solicitudPendiente() != null) return "Resolver solicitud";
        if ("REGISTERED".equals(f.estado()) && !f.observada()) return "Revisar y validar";
        if ("VALIDATED_BY_STATION".equals(f.estado())) return "Asignar detective";
        return null;
    }
}
