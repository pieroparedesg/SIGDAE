package pe.edu.unmsm.sigdae.inbox;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Solo presentación. El dato guardado de la denuncia 31803 está dañado y es inmutable por RN14; no se modifica la base.
 *
 * <p>Los repositorios pasan por aquí los textos libres que leen. Solo actúa si el texto trae U+FFFD (el carácter de
 * reemplazo), y solo corrige una palabra cuando el diccionario cerrado tiene <b>una única</b> forma posible poniendo
 * una letra con tilde en cada posición dañada. Si no hay coincidencia, o hay varias, la palabra queda como está.</p>
 */
public final class TextoReparador {

    private static final char DANADO = '�';
    private static final String CON_MARCA = "áéíóúüñ";
    private static final Pattern PALABRA = Pattern.compile("[\\p{L}\\uFFFD]+");

    /*
     * Palabras de las observaciones demo y de uso común en ellas. Donde la forma dañada puede ser dos palabras
     * (está/esté, será/seré, confirmó/confirmé) figuran ambas a propósito: así no se adivina.
     */
    private static final List<String> DICCIONARIO = List.of(
            "dirección", "número", "números", "teléfono", "teléfonos", "observación", "corrección", "ubicación",
            "información", "descripción", "investigación", "declaración", "intervención", "fiscalía", "líneas", "línea",
            "dueño", "dueña", "más", "aún",
            "está", "esté", "será", "seré", "confirmó", "confirmé", "solicitó", "solicité", "realizó",
            "entrevisté", "entrevistó");

    private TextoReparador() { }

    public static String reparar(String texto) {
        return reparar(texto, DICCIONARIO);
    }

    static String reparar(String texto, List<String> diccionario) {
        if (texto == null || texto.indexOf(DANADO) < 0) {
            return texto;
        }
        return PALABRA.matcher(texto).replaceAll(m -> Matcher.quoteReplacement(palabra(m.group(), diccionario)));
    }

    private static String palabra(String rota, List<String> diccionario) {
        if (rota.indexOf(DANADO) < 0) {
            return rota;
        }
        List<String> posibles = diccionario.stream().filter(d -> encaja(rota, d)).distinct().toList();
        if (posibles.size() != 1) {
            return rota;
        }
        String buena = posibles.get(0);
        String sanas = rota.replace(String.valueOf(DANADO), "");
        boolean mayusculas = sanas.length() > 1 && sanas.equals(sanas.toUpperCase(Locale.ROOT));
        StringBuilder r = new StringBuilder(rota);
        for (int i = 0; i < r.length(); i++) {
            if (r.charAt(i) == DANADO) {
                r.setCharAt(i, mayusculas ? Character.toUpperCase(buena.charAt(i)) : buena.charAt(i));
            }
        }
        return r.toString();
    }

    private static boolean encaja(String rota, String buena) {
        if (rota.length() != buena.length()) {
            return false;
        }
        for (int i = 0; i < rota.length(); i++) {
            char a = rota.charAt(i), b = buena.charAt(i);
            boolean igual = a == DANADO ? CON_MARCA.indexOf(b) >= 0 : Character.toLowerCase(a) == b;
            if (!igual) {
                return false;
            }
        }
        return true;
    }
}
