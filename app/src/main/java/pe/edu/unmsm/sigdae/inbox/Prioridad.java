package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * La misma regla que {@code pkg_ui_query.priority_of} (script 37), para las pantallas del detective:
 * {@code list_my_cases} trae estado, fecha de registro, monto y moneda, pero no la prioridad.
 * Si la regla cambia en la base, hay que cambiarla también aquí.
 */
public final class Prioridad {

    private static final BigDecimal CAMBIO_USD = new BigDecimal("3.80");
    private static final BigDecimal MONTO_ALTO = new BigDecimal("18000");
    private static final BigDecimal MONTO_BAJO = new BigDecimal("6000");
    private static final long DIAS_ALTA = 900, DIAS_BAJA = 540;

    private Prioridad() { }

    /** HIGH, MEDIUM, LOW o NONE. */
    public static String de(String estado, LocalDateTime registrada, BigDecimal monto, String moneda, LocalDateTime ahora) {
        if ("RESOLVED".equals(estado) || "ARCHIVED".equals(estado)) {
            return "NONE";
        }
        BigDecimal soles = monto == null ? BigDecimal.ZERO : "USD".equals(moneda) ? monto.multiply(CAMBIO_USD) : monto;
        double dias = ChronoUnit.SECONDS.between(registrada, ahora) / 86400.0;
        boolean esperando = "REGISTERED".equals(estado) || "VALIDATED_BY_STATION".equals(estado);
        if (soles.compareTo(MONTO_ALTO) >= 0 || (esperando && dias > DIAS_ALTA)) {
            return "HIGH";
        }
        if (soles.compareTo(MONTO_BAJO) < 0 && !(esperando && dias > DIAS_BAJA)) {
            return "LOW";
        }
        return "MEDIUM";
    }
}
