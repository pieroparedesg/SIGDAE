package pe.edu.unmsm.sigdae.inbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextoReparadorTest {

    private static final String SANA =
            "Observación: Falta precisar la dirección exacta y el número de teléfono desde el que llaman.";

    /** La frase real, con U+FFFD en cada tilde, como quedó guardada en la 31803. */
    private static final String ROTA =
            "Observaci�n: Falta precisar la direcci�n exacta y el n�mero de tel�fono desde el que llaman.";

    @Test
    void reparaLaFraseReal() {
        assertEquals(SANA, TextoReparador.reparar(ROTA));
    }

    @Test
    void noTocaUnTextoSano() {
        assertSame(SANA, TextoReparador.reparar(SANA));
        assertSame("Complaint registered", TextoReparador.reparar("Complaint registered"));
        assertNull(TextoReparador.reparar(null));
    }

    @Test
    void dejaIgualLoQueNoEstaEnElDiccionario() {
        String sinCoincidencia = "El c�digo del veh�culo � 5� piso";
        assertEquals(sinCoincidencia, TextoReparador.reparar(sinCoincidencia));
    }

    @Test
    void noAdivinaCuandoHayDosPosibles() {
        assertEquals("est� pendiente", TextoReparador.reparar("est� pendiente"));
        assertEquals("p�so", TextoReparador.reparar("p�so", List.of("páso", "péso")));
        assertEquals("péso", TextoReparador.reparar("p�so", List.of("péso")));
    }

    @Test
    void soloAdmiteLetrasConTildeEnElHueco() {
        // «m�s» no puede convertirse en «mes» ni «mis»
        assertEquals("m�s", TextoReparador.reparar("m�s", List.of("mes", "mis")));
    }

    @Test
    void conservaLasMayusculas() {
        assertEquals("Dirección y TELÉFONO", TextoReparador.reparar("Direcci�n y TEL�FONO"));
    }
}
