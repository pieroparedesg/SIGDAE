package pe.edu.unmsm.sigdae.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.Caso;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.Evento;
import pe.edu.unmsm.sigdae.inbox.Prioridad;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.Solicitud;
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;

/**
 * Lo que muestran el Inicio y «Mis casos» del detective, armado con las funciones que ya existían
 * ({@code list_my_cases}, {@code get_case_timeline}, {@code list_case_requests} y los puntos y sectores de su
 * comisaría). Solo lectura.
 */
@Component
public class CasosDelDetective {

    private static final int POR_LLAMADA = 100;
    private static final int MAX_LLAMADAS = 20;
    private static final int DIAS_ALERTA = 15;

    /** Un caso con lo que sale de su historial. {@code principal} es la acción propia de su estado, o nulo;
     *  sin {@code conHistorial}, {@code dias} cuenta desde la asignación y no es un cambio de estado. */
    public record Ficha(Caso c, String prioridad, long dias, boolean demorado, LocalDateTime ultimoCambio,
                        String nota, LocalDateTime notaFecha, List<String> acciones, String principal, boolean conHistorial) { }

    public record Pedido(long denunciaId, int anio, Solicitud s) { }

    private final SeguimientoRepository seguimiento;
    private final DetalleRepository detalles;
    private final UiQueryRepository uiq;
    private final Etiquetas etiquetas;
    private final ObjectMapper json;

    public CasosDelDetective(SeguimientoRepository seguimiento, DetalleRepository detalles, UiQueryRepository uiq,
                             Etiquetas etiquetas, ObjectMapper json) {
        this.seguimiento = seguimiento;
        this.detalles = detalles;
        this.uiq = uiq;
        this.etiquetas = etiquetas;
        this.json = json;
    }

    /** Todos sus casos, de la asignación más reciente a la más antigua (la función entrega 100 por llamada). */
    public List<Caso> todos(SesionUsuario u) throws SQLException {
        List<Caso> r = new ArrayList<>();
        for (int pagina = 1; pagina <= MAX_LLAMADAS; pagina++) {
            var p = seguimiento.misCasos(u.rol(), u.oficialId(), null, pagina, POR_LLAMADA);
            r.addAll(p.filas());
            if (p.filas().isEmpty() || r.size() >= p.total()) break;
        }
        return r;
    }

    public static boolean activo(String estado) {
        return !"RESOLVED".equals(estado) && !"ARCHIVED".equals(estado);
    }

    /** Las acciones del detective que ya existían, según el estado y si hay una solicitud sin decidir. */
    public static List<String> acciones(String estado, boolean pendiente) {
        List<String> r = new ArrayList<>();
        if ("UNDER_INVESTIGATION".equals(estado) || "INTERVENTION_SCHEDULED".equals(estado)) {
            r.add("avance");
            if (!pendiente) r.add("UNDER_INVESTIGATION".equals(estado) ? "archivo" : "derivacion");
        }
        return r;
    }

    public Ficha ficha(SesionUsuario u, Caso c) throws SQLException {
        List<Evento> eventos = detalles.cronologiaCaso(u.rol(), u.oficialId(), c.id());
        LocalDateTime desde = c.asignado() != null ? c.asignado() : c.registrada();
        LocalDateTime ultimo = desde, notaFecha = null;
        String nota = null;
        if (!eventos.isEmpty()) {
            Evento fin = eventos.get(eventos.size() - 1);
            ultimo = fin.fecha();
            // «en el estado» desde la primera fila de la racha actual: las notas no cambian el estado
            for (int i = eventos.size() - 1; i >= 0 && eventos.get(i).estado().equals(fin.estado()); i--) {
                desde = eventos.get(i).fecha();
            }
            for (int i = eventos.size() - 1; i >= 0 && nota == null; i--) {
                nota = etiquetas.notaPropia(eventos.get(i).motivo());
                if (nota != null) notaFecha = eventos.get(i).fecha();
            }
        }
        LocalDateTime ahora = LocalDateTime.now(Relativo.LIMA);
        long dias = Math.max(0, ChronoUnit.DAYS.between(desde, ahora));
        List<String> acciones = acciones(c.estado(), c.solicitudPendiente() != null);
        String principal = acciones.contains("derivacion") ? "derivacion" : acciones.contains("avance") ? "avance" : null;
        return new Ficha(c, Prioridad.de(c.estado(), c.registrada(), c.monto(), c.moneda(), ahora), dias,
                activo(c.estado()) && dias >= DIAS_ALERTA, ultimo, nota, notaFecha, acciones, principal, !eventos.isEmpty());
    }

    public List<Ficha> fichas(SesionUsuario u, List<Caso> casos) throws SQLException {
        List<Ficha> r = new ArrayList<>();
        for (Caso c : casos) r.add(ficha(u, c));
        return r;
    }

    /** Sus solicitudes de archivo y derivación, la más reciente primero. Revisa como mucho 60 casos. */
    public List<Pedido> solicitudes(SesionUsuario u, List<Caso> casos) throws SQLException {
        List<Pedido> r = new ArrayList<>();
        for (Caso c : casos.subList(0, Math.min(60, casos.size()))) {
            for (Solicitud s : seguimiento.solicitudes(u.rol(), u.oficialId(), c.id())) {
                r.add(new Pedido(c.id(), c.anio(), s));
            }
        }
        r.sort(Comparator.comparing((Pedido p) -> p.s().solicitada()).reversed());
        return r;
    }

    /** Puntos de su comisaría por número de denuncia: los casos de otras comisarías no tienen punto disponible. */
    public Map<Long, UiQueryRepository.PuntoDenuncia> puntos(SesionUsuario u) throws SQLException {
        return uiq.puntos(u.rol(), u.oficialId(), 1000).stream()
                .collect(Collectors.toMap(UiQueryRepository.PuntoDenuncia::id, p -> p, (a, b) -> a));
    }

    public List<UiQueryRepository.SectorGeo> sectores(SesionUsuario u) throws SQLException {
        return uiq.sectoresGeoJson(u.rol(), u.oficialId());
    }

    /** Casos activos con punto, listos para el mapa (sin datos personales). */
    public List<Map<String, Object>> marcadores(List<Caso> activos, Map<Long, UiQueryRepository.PuntoDenuncia> puntos) {
        List<Map<String, Object>> r = new ArrayList<>();
        for (Caso c : activos) {
            var p = puntos.get(c.id());
            if (p == null) continue;
            var mo = etiquetas.modalidad(c.modalidad());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.id());
            m.put("lat", p.lat());
            m.put("lon", p.lon());
            m.put("color", etiquetas.colorModalidad(mo.icono()));
            m.put("modalidad", mo.texto());
            r.add(m);
        }
        return r;
    }

    public String json(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }
}
