package pe.edu.unmsm.sigdae.inbox;

import java.util.Locale;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Una intervención de un caso (pkg_ui_intervention). La fecha llega de la base <b>ya en hora de Lima</b>:
 * no se pasa por {@link Horas}.
 */
public record Intervencion(long id, long denunciaId, String tipo, LocalDateTime fecha, String sector, String resultado,
                           String estado, int efectivos) {

    public boolean programada() { return "SCHEDULED".equals(estado); }
    public boolean pendiente() { return "AWAITING_OUTCOME".equals(estado); }
    public boolean realizada() { return "DONE".equals(estado); }

    public String tipoTexto() { return "PATROL".equals(tipo) ? "Patrullaje" : "Intervención"; }

    private static final DateTimeFormatter CUANDO =
            DateTimeFormatter.ofPattern("EEE dd/MM/yyyy · HH:mm", Locale.forLanguageTag("es-PE"));

    /** «mar 08/12/2026 · 15:30», en hora de Lima. */
    public String cuando() { return fecha.format(CUANDO).replace(".", ""); }

    /** «hoy», «mañana» o «en N días» si está programada; «hace N días» si espera resultado; nulo si ya se realizó. */
    public String relativo(LocalDate hoy) {
        if (realizada()) return null;
        long dias = ChronoUnit.DAYS.between(hoy, fecha.toLocalDate());
        if (dias == 0) return "hoy";
        if (programada()) return dias == 1 ? "mañana" : "en " + dias + " días";
        return dias == -1 ? "hace 1 día" : "hace " + (-dias) + " días";
    }

    private static final Locale ES = Locale.forLanguageTag("es-PE");

    public String hora() { return fecha.format(DateTimeFormatter.ofPattern("HH:mm")); }
    public String diaSemana() { return abreviar("EEE"); }
    public String diaMes() { return fecha.format(DateTimeFormatter.ofPattern("dd")); }

    /** «DIC», o «DIC 2023» si no es del año en curso. */
    public String mes(LocalDate hoy) {
        return abreviar("MMM") + (fecha.getYear() == hoy.getYear() ? "" : " " + fecha.getYear());
    }

    /** «martes 8 de diciembre de 2026», para lectores de pantalla. */
    public String fechaLarga() { return fecha.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", ES)); }

    private String abreviar(String patron) {
        return fecha.format(DateTimeFormatter.ofPattern(patron, ES)).replace(".", "").substring(0, 3).toUpperCase(ES);
    }

    /** «en 40 min», «en 17 h», «mañana» o «en N días»; solo para las programadas. */
    public String cuentaAtras(LocalDateTime ahora) {
        long minutos = ChronoUnit.MINUTES.between(ahora, fecha);
        if (minutos < 60) return "en " + Math.max(1, minutos) + " min";
        if (minutos < 24 * 60) return "en " + minutos / 60 + " h";
        return relativo(ahora.toLocalDate());
    }

    public String estadoTexto() {
        if (programada()) return "Programada";
        if (pendiente()) return "Pendiente de resultado";
        return "WITH_FINDINGS".equals(resultado) ? "Realizada con hallazgos" : "Realizada sin hallazgos";
    }

    /** Las próximas, la más cercana primero. */
    public static List<Intervencion> proximas(List<Intervencion> todas) {
        return todas.stream().filter(Intervencion::programada).sorted(Comparator.comparing(Intervencion::fecha)).toList();
    }

    /** Las programadas para el día siguiente a {@code hoy} (hora de Lima). */
    public static List<Intervencion> deManana(List<Intervencion> todas, LocalDate hoy) {
        return proximas(todas).stream().filter(i -> i.fecha().toLocalDate().equals(hoy.plusDays(1))).toList();
    }

    /** La que se muestra en un caso: la próxima; si no hay, la última sin resultado; si no, la última realizada. */
    public static Optional<Intervencion> destacada(List<Intervencion> delCaso) {
        Optional<Intervencion> proxima = proximas(delCaso).stream().findFirst();
        if (proxima.isPresent()) return proxima;
        Comparator<Intervencion> porFecha = Comparator.comparing(Intervencion::fecha);
        Optional<Intervencion> sinResultado = delCaso.stream().filter(Intervencion::pendiente).max(porFecha);
        return sinResultado.isPresent() ? sinResultado : delCaso.stream().max(porFecha);
    }
}
