package pe.edu.unmsm.sigdae.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import pe.edu.unmsm.sigdae.inbox.Intervencion;

class SeccionesIntervencionTest {

    private static Intervencion i(String estado) {
        return new Intervencion(1, 1, "PATROL", LocalDateTime.of(2026, 12, 1, 10, 0), "Sector", "PENDING", estado, 1);
    }

    private static List<String> orden(List<Intervencion> todas) {
        return CasosDetectiveController.secciones(todas).stream().map(CasosDetectiveController.Seccion::clave).toList();
    }

    @Test
    void conProximasVanPrimeroYSinEllasPasanLasPendientes() {
        assertEquals(List.of("prox", "pend", "hech"), orden(List.of(i("SCHEDULED"), i("DONE"))));
        assertEquals(List.of("pend", "prox", "hech"), orden(List.of(i("AWAITING_OUTCOME"), i("DONE"))));
    }
}
