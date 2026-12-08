package pe.edu.unmsm.sigdae.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;

class NominaTest {

    private static Oficial o(long id, String cip, String nombres, String apellidos, long comisaria) {
        return new Oficial(id, cip, nombres, apellidos, comisaria, "C", 1, "SUBOFFICER", 1, "PATROL", null, null, "ACTIVE", 0);
    }

    private final List<Oficial> todos = List.of(o(1, "00000328", "José", "Campos", 1), o(2, "00003280", "Pedro", "Castro", 1),
            o(3, "00005460", "Pedro", "Castro", 1), o(4, "00007640", "Pedro", "Castro", 2));

    @Test
    void elCipSeBuscaExacto() {
        assertEquals(List.of(1L), Nomina.buscar(todos, "328").stream().map(Oficial::id).toList());
        assertEquals(List.of(1L), Nomina.buscar(todos, "00000328").stream().map(Oficial::id).toList());
        assertEquals(List.of(), Nomina.buscar(todos, "32").stream().map(Oficial::id).toList());
    }

    @Test
    void elNombreSeBuscaSinTildes() {
        assertEquals(List.of(1L), Nomina.buscar(todos, "jose").stream().map(Oficial::id).toList());
        assertEquals(3, Nomina.buscar(todos, "castro").size());
    }

    @Test
    void repetidosSoloDentroDeLaMismaComisaria() {
        assertEquals(Set.of(2L, 3L), Nomina.repetidos(todos));
    }

    @Test
    void jerarquiaYNombresDeFiscalia() {
        Etiquetas e = new Etiquetas();
        List<String> rangos = new java.util.ArrayList<>(List.of("SUBOFFICER", "SUBOFFICER_2", "COMMANDER", "NUEVO", "SERGEANT",
                "LIEUTENANT", "SUBOFFICER_1", "CAPTAIN"));
        rangos.sort(java.util.Comparator.comparingInt(e::ordenRango));
        assertEquals(List.of("COMMANDER", "CAPTAIN", "LIEUTENANT", "SERGEANT", "SUBOFFICER_1", "SUBOFFICER_2", "SUBOFFICER",
                "NUEVO"), rangos);
        assertEquals("Fiscalía 07", e.fiscalia("PROSECUTOR_OFFICE_07"));
        assertEquals("Fiscalía de Lima Norte", e.fiscalia("Fiscalía de Lima Norte"));
    }
}
