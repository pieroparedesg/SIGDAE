package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;

/**
 * La cola del comisario, leída una sola vez de {@code pkg_ui_query.search_inbox} (la misma consulta de la bandeja),
 * para que la campana, el Inicio y «Por atender» cuenten lo mismo. La función entrega como máximo 100 filas por
 * llamada, así que se recorren las páginas.
 */
@Component
public class ColaComisario {

    private static final int POR_LLAMADA = 100;
    private static final int MAX_LLAMADAS = 20;

    private final UiQueryRepository uiq;

    public ColaComisario(UiQueryRepository uiq) {
        this.uiq = uiq;
    }

    public List<UiQueryRepository.Fila> todas(SesionUsuario u, String estado) throws SQLException {
        List<UiQueryRepository.Fila> r = new ArrayList<>();
        for (int pagina = 1; pagina <= MAX_LLAMADAS; pagina++) {
            UiQueryRepository.Pagina p = uiq.buscar(u.rol(), u.oficialId(), estado, null, null, pagina, POR_LLAMADA);
            r.addAll(p.filas());
            if (p.filas().isEmpty() || r.size() >= p.total()) break;
        }
        return r;
    }

    /** Registradas que esperan la validación (las observadas esperan a la mesa), de la que más espera a la que menos. */
    public static List<UiQueryRepository.Fila> porValidar(List<UiQueryRepository.Fila> cola) {
        return porEspera(cola.stream().filter(f -> "REGISTERED".equals(f.estado()) && !f.observada()).toList());
    }

    /** Validadas que todavía no tienen detective, de la que más espera a la que menos. */
    public static List<UiQueryRepository.Fila> sinDetective(List<UiQueryRepository.Fila> cola) {
        return porEspera(cola.stream().filter(f -> "VALIDATED_BY_STATION".equals(f.estado())).toList());
    }

    private static List<UiQueryRepository.Fila> porEspera(List<UiQueryRepository.Fila> filas) {
        return filas.stream().sorted(Comparator.comparing(UiQueryRepository.Fila::enEstadoDesde)).toList();
    }

    /** Más de 24 horas en el estado actual. */
    public static boolean masDe24h(UiQueryRepository.Fila f) {
        return f.enEstadoDesde() != null
                && Duration.between(f.enEstadoDesde(), LocalDateTime.now(Relativo.LIMA)).toHours() >= 24;
    }
}
