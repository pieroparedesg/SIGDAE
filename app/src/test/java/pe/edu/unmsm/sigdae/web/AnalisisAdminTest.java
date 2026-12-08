package pe.edu.unmsm.sigdae.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Division;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;

class AnalisisAdminTest {

    private final Etiquetas etiquetas = new Etiquetas();

    private static Oficial o(long id, long comisaria, String rango, String especialidad, Long supervisor, String estado, long casos) {
        return new Oficial(id, "C" + id, "N" + id, "A" + id, comisaria, "Comisaría " + comisaria, 1, rango,
                especialidad.equals("INVESTIGATION") ? 1 : 2, especialidad, supervisor, null, estado, casos);
    }

    private final List<Oficial> nomina = List.of(
            o(1, 1, "COMMANDER", "INVESTIGATION", null, "ACTIVE", 0),
            o(2, 1, "CAPTAIN", "PATROL", 1L, "ACTIVE", 0),
            o(3, 1, "SUBOFFICER", "INVESTIGATION", 2L, "ACTIVE", 10),
            o(4, 1, "SUBOFFICER", "INVESTIGATION", 2L, "ACTIVE", 0),
            o(5, 1, "SUBOFFICER", "PATROL", null, "INACTIVE", 0),
            o(6, 2, "SUBOFFICER", "PATROL", null, "ACTIVE", 0));

    @Test
    void histogramaSoloDetectivesActivosSinComisario() {
        var h = AnalisisAdmin.histograma(nomina);
        assertEquals(2, h.detectives());
        assertEquals(1, h.enTope());
        assertEquals("5,0", h.promedio());
        assertEquals(11, h.columnas().size());
        assertEquals(1, h.columnas().get(0).detectives());
        assertEquals(1, h.columnas().get(10).detectives());
    }

    @Test
    void piramideOrdenaPorJerarquiaYNoEscondeLosRangosPequenos() {
        var p = AnalisisAdmin.piramide(List.of(new Item(1, "SUBOFFICER", null, 10000), new Item(2, "COMMANDER", null, 1)),
                etiquetas::rango, etiquetas::ordenRango);
        assertEquals("Comandante", p.get(0).texto());
        assertEquals(2.0, p.get(0).ancho());
        assertEquals(100.0, p.get(1).ancho());
        assertEquals("<0,1 %", p.get(0).porcentaje());
    }

    @Test
    void calorSumaPorDivision() {
        var divisiones = AnalisisAdmin.divisiones(List.of(new Division(7, "División Policial 01", "Norte", 1),
                new Division(8, "División Policial 02", "Sur", 1)));
        var comisarias = List.of(new Comisaria(1, 7, "", "A", "", "", 0, 5), new Comisaria(2, 8, "", "B", "", "", 0, 1));
        var c = AnalisisAdmin.calor(nomina, comisarias, divisiones,
                List.of(new Item(1, "INVESTIGATION", null, 3), new Item(2, "PATROL", null, 3)), etiquetas::especialidad);
        assertEquals("01", divisiones.get(0).numero());
        assertEquals(6, c.total());
        assertEquals(5, c.filas().get(0).total());
        assertEquals(3, c.filas().get(0).celdas().get(0).total());
        assertEquals(1.0, c.filas().get(0).celdas().get(0).intensidad());
        assertEquals(List.of(3L, 3L), c.totales());
    }

    @Test
    void comisariaConAlertasYOrganigrama() {
        var comisarias = List.of(new Comisaria(1, 7, "D", "A", "", "", 0, 5), new Comisaria(2, 8, "D", "B", "", "", 0, 1));
        var r = PersonalComisaria.renglones(comisarias, nomina);
        assertTrue(!r.get(0).sinComandante() && !r.get(0).sinSupervisores());
        assertTrue(r.get(1).sinComandante() && r.get(1).sinSupervisores());
        var d = PersonalComisaria.detalle(1, nomina, etiquetas, o -> true, null, 1);
        assertEquals(5, d.total());
        assertEquals(1, d.inactivos());
        assertEquals(1, d.comandantes().size());
        assertEquals(2, d.supervisores().get(0).aCargo());
        assertEquals(2, d.personal());
        assertEquals(0, d.sinSupervisor());
        assertEquals("Investigación", d.grupos().get(0).especialidad());
        assertEquals("COMMANDER", d.grupos().get(0).filas().get(0).rango());
    }

    @org.junit.jupiter.api.Test
    void tituloDelFiltroActivo() {
        assertEquals("Inactivos", PersonalComisaria.titulo("INACTIVE", null, null));
        assertEquals("Capitanes", PersonalComisaria.titulo("", "Capitanes", null));
        assertEquals("Inactivos y capitanes", PersonalComisaria.titulo("INACTIVE", "Capitanes", null));
        assertEquals("Activos y S1 PNP", PersonalComisaria.titulo("ACTIVE", "S1 PNP", null));
        assertEquals("Inactivos de suboficiales y demás rangos", PersonalComisaria.titulo("INACTIVE", PersonalComisaria.BASE, null));
        assertEquals("Capitanes · Patrullaje", PersonalComisaria.titulo(null, "Capitanes", "Patrullaje"));
        assertEquals("", PersonalComisaria.titulo("", null, null));
    }
}
