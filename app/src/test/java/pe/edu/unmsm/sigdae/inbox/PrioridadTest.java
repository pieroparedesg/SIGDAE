package pe.edu.unmsm.sigdae.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class PrioridadTest {

    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 12, 7, 12, 0);

    private static String de(String estado, int diasAtras, String monto, String moneda) {
        return Prioridad.de(estado, AHORA.minusDays(diasAtras), monto == null ? null : new BigDecimal(monto), moneda, AHORA);
    }

    @Test
    void porMontoConLosMismosCortesQueLaBase() {
        assertEquals("HIGH", de("UNDER_INVESTIGATION", 1, "18000", "PEN"));
        assertEquals("MEDIUM", de("UNDER_INVESTIGATION", 1, "6000", "PEN"));
        assertEquals("LOW", de("UNDER_INVESTIGATION", 1, "5999.99", "PEN"));
        assertEquals("HIGH", de("UNDER_INVESTIGATION", 1, "5000", "USD"));
        assertEquals("LOW", de("UNDER_INVESTIGATION", 2000, null, null));
    }

    @Test
    void laEsperaSoloPesaAntesDeLaInvestigacion() {
        assertEquals("HIGH", de("REGISTERED", 901, null, null));
        assertEquals("MEDIUM", de("VALIDATED_BY_STATION", 541, null, null));
        assertEquals("LOW", de("REGISTERED", 540, null, null));
    }

    @Test
    void lasCerradasNoTienenPrioridad() {
        assertEquals("NONE", de("RESOLVED", 1, "90000", "PEN"));
        assertEquals("NONE", de("ARCHIVED", 1, "90000", "PEN"));
    }
}
