package pe.edu.unmsm.sigdae.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class IntervencionTest {

    private static Intervencion i(long id, String estado, String fecha) {
        return new Intervencion(id, 1, "PATROL", LocalDateTime.parse(fecha), "Sector", "PENDING", estado, 1);
    }

    private final Intervencion lejana = i(1, "SCHEDULED", "2026-12-20T10:00");
    private final Intervencion manana = i(2, "SCHEDULED", "2026-12-08T23:30");
    private final Intervencion sinResultado = i(3, "AWAITING_OUTCOME", "2026-11-01T10:00");
    private final Intervencion hecha = i(4, "DONE", "2026-12-01T10:00");

    @Test
    void lasProximasVanDeLaMasCercanaALaMasLejana() {
        assertEquals(List.of(manana, lejana), Intervencion.proximas(List.of(lejana, hecha, manana)));
    }

    @Test
    void deMananaSoloLasDelDiaSiguiente() {
        assertEquals(List.of(manana), Intervencion.deManana(List.of(lejana, manana, hecha), LocalDate.of(2026, 12, 7)));
        assertEquals(List.of(), Intervencion.deManana(List.of(manana), LocalDate.of(2026, 12, 8)));
    }

    @Test
    void laCuentaAtrasPasaDeHorasADias() {
        assertEquals("en 30 min", manana.cuentaAtras(LocalDateTime.parse("2026-12-08T23:00")));
        assertEquals("en 17 h", manana.cuentaAtras(LocalDateTime.parse("2026-12-08T06:00")));
        assertEquals("mañana", manana.cuentaAtras(LocalDateTime.parse("2026-12-07T08:00")));
        assertEquals("en 13 días", lejana.cuentaAtras(LocalDateTime.parse("2026-12-07T08:00")));
    }

    @Test
    void laInsigniaLlevaElAnioSoloSiNoEsElActual() {
        assertEquals("MAR", manana.diaSemana());
        assertEquals("08", manana.diaMes());
        assertEquals("DIC", manana.mes(LocalDate.of(2026, 1, 1)));
        assertEquals("DIC 2026", manana.mes(LocalDate.of(2027, 1, 1)));
    }

    @Test
    void laReferenciaRelativaDependeDelEstado() {
        LocalDate hoy = LocalDate.of(2026, 12, 7);
        assertEquals("mañana", manana.relativo(hoy));
        assertEquals("en 13 días", lejana.relativo(hoy));
        assertEquals("hace 36 días", sinResultado.relativo(hoy));
        assertEquals("hoy", i(9, "AWAITING_OUTCOME", "2026-12-07T00:10").relativo(hoy));
        assertEquals(null, hecha.relativo(hoy));
    }

    @Test
    void laDestacadaPrefiereLaProximaYLuegoLaSinResultado() {
        assertEquals(manana, Intervencion.destacada(List.of(hecha, sinResultado, lejana, manana)).orElseThrow());
        assertEquals(sinResultado, Intervencion.destacada(List.of(hecha, sinResultado)).orElseThrow());
        assertEquals(hecha, Intervencion.destacada(List.of(hecha)).orElseThrow());
        assertEquals(true, Intervencion.destacada(List.of()).isEmpty());
    }
}
