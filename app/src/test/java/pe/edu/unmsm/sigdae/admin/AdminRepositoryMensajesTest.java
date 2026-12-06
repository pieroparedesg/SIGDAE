package pe.edu.unmsm.sigdae.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Mensajes en español de las restricciones de la base (llaves foraneas, triggers de nombres fijos, duplicados). */
class AdminRepositoryMensajesTest {

    @Test
    void nombresFijosProtegidosPorLaBase() {
        for (int ora : new int[] {20071, 20072, 20073}) {
            String m = AdminRepository.mensaje(ora, "editar", "rango", "Comandante");
            assertEquals("«Comandante» lo usan las reglas del sistema: la base no permite renombrarlo ni eliminarlo.", m);
        }
    }

    @Test
    void registroEnUsoNoSeElimina() {
        String m = AdminRepository.mensaje(20002, "eliminar", "modalidad", "Cobro de cupos");
        assertTrue(m.startsWith("No se puede eliminar «Cobro de cupos»: está en uso"), m);
        assertEquals(m, AdminRepository.mensaje(2292, "eliminar", "modalidad", "Cobro de cupos"));
    }

    @Test
    void duplicadoYSectorConDenuncias() {
        assertTrue(AdminRepository.mensaje(1, "crear", "moneda", "USD").contains("Ya existe un registro"));
        assertTrue(AdminRepository.mensaje(20061, "editar", "sector", "S").contains("ya tiene denuncias"));
    }

    @Test
    void codigoDesconocido() {
        assertNull(AdminRepository.mensaje(99999, "crear", "x", "y"));
    }
}
