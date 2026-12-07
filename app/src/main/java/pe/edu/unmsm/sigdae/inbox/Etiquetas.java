package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Textos en español, colores e iconos para los codigos (en ingles) que guarda la base. */
@Component("etiquetas")
public class Etiquetas {

    public record Estado(String texto, String color, String icono) { }
    public record Modalidad(String texto, String icono) { }

    private static final Map<String, Estado> ESTADOS = Map.of(
            "REGISTERED", new Estado("Registrada", "#4B5563", "file-text"),
            "VALIDATED_BY_STATION", new Estado("Validada", "#0E7490", "badge-check"),
            "UNDER_INVESTIGATION", new Estado("En investigación", "#005643", "user-round-search"),
            "INTERVENTION_SCHEDULED", new Estado("Intervención programada", "#1D4E89", "calendar-clock"),
            "REFERRED_TO_PROSECUTOR", new Estado("Derivada a fiscalía", "#4338CA", "gavel"),
            "RESOLVED", new Estado("Resuelta", "#15803D", "circle-check"),
            "ARCHIVED", new Estado("Archivada", "#4B5563", "archive"),
            // Estado derivado (no es del catalogo): REGISTERED con observacion del comisario.
            "OBSERVED", new Estado("Observada", "#B91C1C", "circle-alert"));

    private static final Map<String, Modalidad> MODALIDADES = Map.of(
            "BUSINESS_PROTECTION_FEE", new Modalidad("Cobro de cupos a negocios", "store"),
            "PHONE_EXTORTION", new Modalidad("Extorsión telefónica", "phone-incoming"),
            "BUS_STOP_COLLECTION", new Modalidad("Cobro a transportistas", "bus"),
            "LOAN_SHARK_COLLECTION", new Modalidad("Préstamo «gota a gota»", "hand-coins"),
            "PROPERTY_DAMAGE_ATTACK", new Modalidad("Atentado contra la propiedad", "siren"));

    public static final Map<String, String> CANALES = new java.util.LinkedHashMap<>();
    static {
        CANALES.put("IN_PERSON", "En persona");
        CANALES.put("PHONE", "Llamada telefónica");
        CANALES.put("MESSAGING", "Mensajería (WhatsApp, Telegram)");
        CANALES.put("SOCIAL_MEDIA", "Redes sociales");
    }

    public static final Map<String, String> FRECUENCIAS = new java.util.LinkedHashMap<>();
    static {
        FRECUENCIAS.put("ONE_TIME", "Pago único");
        FRECUENCIAS.put("DAILY", "Diario");
        FRECUENCIAS.put("WEEKLY", "Semanal");
        FRECUENCIAS.put("MONTHLY", "Mensual");
    }

    public boolean esEstadoValido(String codigo) { return ESTADOS.containsKey(codigo); }

    /** Una fila de la cronologia lista para mostrar: etiqueta, color, icono y texto en español. */
    public record EventoVista(String etiqueta, String color, String icono, String oficial,
                              java.time.LocalDateTime fecha, String texto) { }

    private static final Map<String, String> NOTAS = Map.of(
            "Complaint registered", "Denuncia registrada",
            "Validated by the station commander", "Validada por el comisario de la comisaría",
            "Principal detective assigned", "Detective principal asignado",
            "Intervention scheduled", "Intervención programada",
            "Referred to the prosecutor office", "Derivada a la Fiscalía");
    private static final java.util.List<String[]> PREFIJOS = java.util.List.of(
            new String[] {"Progress: ", "Avance: "},
            new String[] {"Archive requested: ", "Solicitud de archivo: "},
            new String[] {"Referral requested: ", "Solicitud de derivación: "},
            new String[] {"Request rejected: ", "Solicitud rechazada: "},
            new String[] {"Corrected: ", "Corrección: "});

    /** Traduce las notas que escribe el sistema (en ingles); el texto libre de los usuarios queda tal cual. */
    public String nota(String remarks) {
        if (remarks == null) {
            return null;
        }
        if (NOTAS.containsKey(remarks)) {
            return NOTAS.get(remarks);
        }
        for (String[] p : PREFIJOS) {
            if (remarks.startsWith(p[0])) {
                return p[1] + remarks.substring(p[0].length());
            }
        }
        if (remarks.matches("Step \\d+ completed")) {
            return "Etapa " + remarks.replaceAll("\\D", "") + " completada (datos iniciales)";
        }
        return remarks;
    }

    /**
     * Una fila con el mismo estado que la anterior es una nota, no un cambio de estado: observacion del comisario
     * (REGISTERED), avance, solicitud o rechazo, segun su texto.
     */
    public java.util.List<EventoVista> lineaTiempo(java.util.List<Evento> eventos) {
        java.util.List<EventoVista> r = new java.util.ArrayList<>();
        String previo = null;
        for (Evento ev : eventos) {
            Estado es = estado(ev.estado());
            String etiqueta = es.texto();
            if (ev.estado().equals(previo)) {
                String m = ev.motivo() == null ? "" : ev.motivo();
                if ("REGISTERED".equals(ev.estado()) && m.startsWith("Corrected: ")) {
                    es = new Estado("Corregida", "#15803D", "circle-check");
                    etiqueta = es.texto();
                } else if ("REGISTERED".equals(ev.estado())) {
                    es = estado("OBSERVED");
                    etiqueta = es.texto();
                } else if (m.startsWith("Progress: ")) {
                    etiqueta = "Avance";
                } else if (m.startsWith("Archive requested: ") || m.startsWith("Referral requested: ")) {
                    etiqueta = "Solicitud del detective";
                } else if (m.startsWith("Request rejected: ")) {
                    etiqueta = "Solicitud rechazada";
                } else {
                    etiqueta = "Nota";
                }
            }
            r.add(new EventoVista(etiqueta, es.color(), es.icono(), ev.oficial(), ev.fecha(), nota(ev.motivo())));
            previo = ev.estado();
        }
        return r;
    }

    public String tipoSolicitud(String codigo) {
        return "ARCHIVE".equals(codigo) ? "Archivo anticipado" : "Derivación a Fiscalía";
    }

    public Estado estadoSolicitud(String codigo) {
        return switch (codigo == null ? "" : codigo) {
            case "APPROVED" -> new Estado("Aprobada", "#15803D", "circle-check");
            case "REJECTED" -> new Estado("Rechazada", "#B91C1C", "circle-alert");
            default -> new Estado("Pendiente de decisión", "#A9843C", "clock-alert");
        };
    }

    public String rango(String codigo) {
        return switch (codigo == null ? "" : codigo) {
            case "SUBOFFICER" -> "Suboficial";
            case "SUBOFFICER_1" -> "S1 PNP";
            case "SUBOFFICER_2" -> "S2 PNP";
            case "SERGEANT" -> "Sargento";
            case "LIEUTENANT" -> "Teniente";
            case "CAPTAIN" -> "Capitán";
            case "COMMANDER" -> "Comandante";
            default -> codigo;
        };
    }

    public String especialidad(String codigo) {
        return switch (codigo == null ? "" : codigo) {
            case "INVESTIGATION" -> "Investigación";
            case "STATION_DESK" -> "Mesa de denuncias";
            case "STATION_COMMAND" -> "Comisario";
            case "PATROL" -> "Patrullaje";
            case "INTELLIGENCE" -> "Inteligencia";
            case "TRAFFIC" -> "Tránsito";
            case "COMMUNITY_POLICING" -> "Policía comunitaria";
            case "FORENSICS" -> "Criminalística";
            case "ADMINISTRATION" -> "Administración";
            case "ANTI_EXTORTION" -> "Antiextorsión";
            default -> codigo;
        };
    }

    public String frecuencia(String codigo) {
        return codigo == null ? "—" : FRECUENCIAS.getOrDefault(codigo, codigo);
    }

    public Estado estado(String codigo) {
        return ESTADOS.getOrDefault(codigo, new Estado(codigo, "#4B5563", "file-text"));
    }

    public Modalidad modalidad(String codigo) {
        return MODALIDADES.getOrDefault(codigo, new Modalidad(codigo, "file-text"));
    }

    public String monto(BigDecimal monto, String moneda) {
        if (monto == null) {
            return "—";
        }
        String simbolo = switch (moneda == null ? "" : moneda) {
            case "PEN" -> "S/ ";
            case "USD" -> "US$ ";
            case "EUR" -> "€ ";
            default -> moneda == null ? "" : moneda + " ";
        };
        DecimalFormat df = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-PE")));
        return simbolo + df.format(monto);
    }
}
