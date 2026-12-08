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
    void delProximoDiaJuntaLasDeEsaFecha() {
        Intervencion otra = i(5, "SCHEDULED", "2026-12-08T08:00");
        assertEquals(List.of(otra, manana), Intervencion.delProximoDia(List.of(lejana, manana, otra, hecha)));
        assertEquals(List.of(), Intervencion.delProximoDia(List.of(hecha, sinResultado)));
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
