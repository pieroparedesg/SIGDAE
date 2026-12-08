package pe.edu.unmsm.sigdae.web;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import pe.edu.unmsm.sigdae.inbox.Detalle;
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
    private static final int MOVIMIENTOS = 16;
    private static final int DETECTIVES_POR_PAGINA = 10;
    static final String PENDIENTE = "PENDING_ACTION";

    private final UiQueryRepository uiq;
    private final SeguimientoRepository seguimiento;
    private final DetalleRepository detalles;
    private final RegistroRepository registro;

    private final ColaComisario cola;
    private final Relativo relativo;
    private final pe.edu.unmsm.sigdae.inbox.Etiquetas etiquetas;

    public BandejaController(UiQueryRepository uiq, SeguimientoRepository seguimiento, DetalleRepository detalles,
                             RegistroRepository registro, ColaComisario cola, Relativo relativo,
                             pe.edu.unmsm.sigdae.inbox.Etiquetas etiquetas) {
        this.cola = cola;
        this.relativo = relativo;
        this.etiquetas = etiquetas;
        this.uiq = uiq;
        this.seguimiento = seguimiento;
        this.detalles = detalles;
        this.registro = registro;
    }

    @GetMapping("/comisario")
    public String bandeja(HttpSession s, Model m, @RequestParam(required = false) String estado,
                          @RequestParam(required = false) String q, @RequestParam(required = false) Long modalidad,
                          @RequestParam(defaultValue = "1") int pagina) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        String filtro = normalizar(estado);
        String texto = q == null ? "" : q.trim();
        m.addAttribute("u", u);
        m.addAttribute("filtro", filtro);
        m.addAttribute("q", texto);
        m.addAttribute("modalidadSel", modalidad);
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
            m.addAttribute("retrasadas", ColaComisario.porValidar(cola.todas(u, "WAITING_VALIDATION")).stream()
                    .filter(ColaComisario::masDe24h).count());
            LocalDate hoy = LocalDate.now(Relativo.LIMA);
            List<InicioController.Dia> dias = InicioController.dias(uiq.libro(u.rol(), u.oficialId(), MOVIMIENTOS),
                    hoy, relativo, etiquetas);
            m.addAttribute("dias", dias);
            m.addAttribute("sinMovimientosHoy", dias.isEmpty() || !"Hoy".equals(dias.get(0).titulo()));
        } catch (SQLException e) {
            // Solo el codigo ORA y el rol: nunca el mensaje completo ni datos de conexion.
            log.warn("No se pudo cargar la bandeja del comisario (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", MesaController.MSG_BD);
        }
        return "bandeja";
    }

    /** Un caso activo de un detective, para los enlaces de la página Detectives. */
    public record CasoDet(long id, int anio) { }

    public record FilaDet(DetectiveCarga d, List<CasoDet> casos) {
        /** Casos activos que no figuran en esta comisaría. */
        public int fuera() { return Math.max(0, d.activos() - casos.size()); }
    }

    @GetMapping("/comisario/detectives")
    public String detectives(HttpSession s, Model m, @RequestParam(required = false) String q,
                             @RequestParam(defaultValue = "carga") String orden,
                             @RequestParam(defaultValue = "1") int pagina) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        String texto = q == null ? "" : q.trim();
        String por = List.of("carga", "cupo", "nombre").contains(orden) ? orden : "carga";
        m.addAttribute("u", u);
        m.addAttribute("q", texto);
        m.addAttribute("orden", por);
        try {
            List<DetectiveCarga> todos = detalles.detectives(u.rol(), u.oficialId());
            Comparator<DetectiveCarga> nombre = Comparator.comparing(d -> plano(d.nombre()));
            Comparator<DetectiveCarga> criterio = switch (por) {
                case "cupo" -> Comparator.comparingInt(DetectiveCarga::activos).thenComparing(nombre);
                case "nombre" -> nombre.thenComparing(DetectiveCarga::cip);
                default -> Comparator.comparingInt(DetectiveCarga::activos).reversed().thenComparing(nombre);
            };
            String buscado = plano(texto);
            List<DetectiveCarga> filtrados = todos.stream()
                    .filter(d -> buscado.isEmpty() || plano(d.nombre() + " " + d.cip()).contains(buscado))
                    .sorted(criterio).toList();
            int paginas = Math.max(1, (filtrados.size() + DETECTIVES_POR_PAGINA - 1) / DETECTIVES_POR_PAGINA);
            int actual = Math.min(Math.max(1, pagina), paginas);
            int desde = (actual - 1) * DETECTIVES_POR_PAGINA;
            List<DetectiveCarga> visibles = filtrados.subList(desde, Math.min(desde + DETECTIVES_POR_PAGINA, filtrados.size()));

            Map<Long, List<CasoDet>> casos = casosPorDetective(u, visibles);
            m.addAttribute("filas", visibles.stream().map(d -> new FilaDet(d, casos.getOrDefault(d.id(), List.of()))).toList());
            m.addAttribute("total", todos.size());
            m.addAttribute("encontrados", filtrados.size());
            m.addAttribute("desde", filtrados.isEmpty() ? 0 : desde + 1);
            m.addAttribute("hasta", desde + visibles.size());
            m.addAttribute("pagina", actual);
            m.addAttribute("paginas", paginas);
            m.addAttribute("conCupo", todos.stream().filter(d -> !d.sinCupo()).count());
            m.addAttribute("sinCupo", todos.stream().filter(DetectiveCarga::sinCupo).count());
            m.addAttribute("cuposLibres", todos.stream().mapToInt(DetectiveCarga::libres).sum());
        } catch (SQLException e) {
            log.warn("No se pudo cargar la lista de detectives (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", MesaController.MSG_BD);
        }
        return "detectives";
    }

    /**
     * Casos en trámite de los detectives visibles. La bandeja solo trae el nombre del detective principal, y en la
     * comisaría puede haber casos de otro oficial con el mismo nombre que no está en la lista; por eso el nombre solo
     * sirve para descartar y el detalle de cada denuncia confirma el id.
     */
    private Map<Long, List<CasoDet>> casosPorDetective(SesionUsuario u, List<DetectiveCarga> visibles) throws SQLException {
        Set<Long> ids = visibles.stream().map(DetectiveCarga::id).collect(Collectors.toSet());
        Set<String> nombres = visibles.stream().map(DetectiveCarga::nombre).collect(Collectors.toSet());
        Map<Long, List<CasoDet>> r = new HashMap<>();
        for (UiQueryRepository.Fila f : cola.todas(u, "IN_PROGRESS")) {
            if (f.detective() == null || !nombres.contains(f.detective())) continue;
            Long id = detalles.detalle(u.rol(), u.oficialId(), f.id()).map(Detalle::detectiveId).orElse(null);
            if (id != null && ids.contains(id)) r.computeIfAbsent(id, k -> new ArrayList<>()).add(new CasoDet(f.id(), f.anio()));
        }
        return r;
    }

    /** Minúsculas sin tildes, para buscar y ordenar. */
    private static String plano(String t) {
        return Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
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
