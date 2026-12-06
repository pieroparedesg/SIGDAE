package pe.edu.unmsm.sigdae.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Los errores de la base se muestran en español claro, sin texto técnico de Oracle. */
class AccionesRepositoryMensajesTest {

    @Test
    void observarUnaDenunciaQueYaNoEstaRegistrada() {
        assertEquals("Solo se puede observar una denuncia que sigue en estado «Registrada».",
                AccionesRepository.mensaje(20024, "observar", null));
    }

    @Test
    void soloElComisarioDeLaComisariaPuedeActuar() {
        assertEquals("Solo el comisario de la comisaría de la denuncia puede validarla.",
                AccionesRepository.mensaje(20021, "asignar", null));
    }

    @Test
    void detectiveConCasosMaximos() {
        DetectiveCarga d = new DetectiveCarga(110, "00000110", "Rosa Huaman", "LIEUTENANT", 10, 10);
        String m = AccionesRepository.mensaje(20011, "asignar", d);
        assertTrue(m.startsWith("Rosa Huaman ya tiene 10 casos activos"), m);
    }

    @Test
    void elMismoCodigoUnicoSeExplicaSegunLaAccion() {
        assertTrue(AccionesRepository.mensaje(1, "solicitud", null).contains("solicitud pendiente"));
        assertTrue(AccionesRepository.mensaje(1, "asignar", null).contains("detective principal"));
    }

    @Test
    void ningunMensajeMencionaOracle() {
        for (int ora : new int[] {20011, 20012, 20013, 20015, 20017, 20020, 20021, 20023, 20024, 20031, 20032, 20033,
                20034, 20035, 20036, 20037, 20038, 20039, 20040, 20001, 1, 2291}) {
            String m = AccionesRepository.mensaje(ora, "asignar", null);
            assertNotNull(m, "ORA-" + ora);
            assertTrue(!m.contains("ORA-") && !m.contains("RAISE") && !m.contains("PL/SQL"), m);
        }
    }

    @Test
    void unCodigoDesconocidoNoSeInventa() {
        assertNull(AccionesRepository.mensaje(99999, "asignar", null));
    }
}
