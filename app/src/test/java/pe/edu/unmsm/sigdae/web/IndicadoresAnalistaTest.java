package pe.edu.unmsm.sigdae.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pe.edu.unmsm.sigdae.mapa.Resultados.Conteo;

class IndicadoresAnalistaTest {

    @Test
    void elRankingOrdenaPorCantidadYLuegoPorAlzaYOmiteLosVacios() {
        var r = IndicadoresAnalista.ordenar(Map.of(1L, 5L, 2L, 5L, 3L, 9L, 4L, 0L), Map.of(1L, 4L, 2L, 1L),
                Map.of(1L, "Sector 001", 2L, "Sector 002", 3L, "Sector 003"), 5);
        assertEquals(List.of("Sector 003", "Sector 002", "Sector 001"), r.stream().map(IndicadoresAnalista.Puesto::sector).toList());
        assertEquals(List.of(1, 2, 3), r.stream().map(IndicadoresAnalista.Puesto::puesto).toList());
        assertEquals(4, r.get(1).diferencia());
    }

    @Test
    void lasPartesSumanCienYAvanzanEnLaDona() {
        var r = IndicadoresAnalista.partes(List.of(new Conteo(1, "A", "A", 3), new Conteo(2, "B", "B", 1)), c -> c, c -> "#000");
        assertEquals(75, r.get(0).porcentaje());
        assertEquals(25.0, r.get(0).desfase());
        assertEquals(-50.0, r.get(1).desfase());
    }

    @Test
    void sinDenunciasNoDivideEntreCero() {
        var r = IndicadoresAnalista.partes(List.of(new Conteo(1, "A", "A", 0)), c -> c, c -> "#000");
        assertEquals(0, r.get(0).porcentaje());
    }
}
