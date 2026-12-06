package pe.edu.unmsm.sigdae.web;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Textos de fecha para la interfaz, en hora de Lima: «hace 2 h», saludo y fecha larga. Solo presentación. */
@Component("relativo")
public class Relativo {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    private static final DateTimeFormatter LARGA = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", Locale.forLanguageTag("es-PE"));

    /** «hace 5 min», «hace 2 h», «hace 3 d», «hace 4 meses», «hace 2 años». {@code lima} es hora local de Lima. */
    public String hace(LocalDateTime lima) {
        if (lima == null) {
            return "";
        }
        Duration d = Duration.between(lima, LocalDateTime.now(LIMA));
        long min = Math.max(0, d.toMinutes());
        if (min < 1) {
            return "hace un momento";
        }
        if (min < 60) {
            return "hace " + min + " min";
        }
        long h = min / 60;
        if (h < 24) {
            return "hace " + h + " h";
        }
        long dias = h / 24;
        if (dias < 60) {
            return "hace " + dias + " d";
        }
        long meses = dias / 30;
        if (meses < 24) {
            return "hace " + meses + " meses";
        }
        return "hace " + (dias / 365) + " años";
    }

    public String saludo() {
        int h = LocalDateTime.now(LIMA).getHour();
        return h < 12 ? "Buenos días" : h < 19 ? "Buenas tardes" : "Buenas noches";
    }

    public String fechaLarga() {
        String s = LocalDateTime.now(LIMA).format(LARGA);
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
