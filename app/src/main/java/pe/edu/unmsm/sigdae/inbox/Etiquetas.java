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
    public record Modalidad(String texto, String icono, String color) { }

    /** Icono y tono (rojo, ambar, azul, oro, verde, gris) de un indicador o filtro. */
    public record Indicador(String icono, String tono) { }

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

    /*
     * Único mapa de modalidades: nombre, icono (fragments/modalidad) y color de acento. Las cinco primeras son las del
     * catálogo; amenaza, retención y ciberextorsión aún no existen y quedan listas por si el administrador las crea.
     */
    private static final Map<String, Modalidad> MODALIDADES = Map.of(
            "BUSINESS_PROTECTION_FEE", new Modalidad("Cobro de cupos a negocios", "m-cupos", "#8A5300"),
            "PHONE_EXTORTION", new Modalidad("Extorsión telefónica", "m-telefono", "#1D4E89"),
            "BUS_STOP_COLLECTION", new Modalidad("Cobro a transportistas", "m-transporte", "#5B3A9B"),
            "LOAN_SHARK_COLLECTION", new Modalidad("Préstamo «gota a gota»", "m-gota", "#0B6E6E"),
            "PROPERTY_DAMAGE_ATTACK", new Modalidad("Atentado contra la propiedad", "m-atentado", "#B4232A"),
            "THREAT", new Modalidad("Amenaza", "m-amenaza", "#B04A0E"),
            "KIDNAPPING", new Modalidad("Secuestro o extorsión con retención", "m-retencion", "#8B1E5B"),
            "CYBER_EXTORTION", new Modalidad("Ciberextorsión", "m-ciber", "#4D6B12"));

    /** Otras formas de escribir las tres que aún no están en el catálogo. */
    private static final Map<String, String> ALIAS = Map.of("AMENAZA", "THREAT", "SECUESTRO", "KIDNAPPING",
            "KIDNAPPING_EXTORTION", "KIDNAPPING", "CIBEREXTORSION", "CYBER_EXTORTION", "CYBEREXTORTION", "CYBER_EXTORTION");

    private static final String ICONO_OTRA = "m-otra";
    private static final String COLOR_OTRA = "#4B5563";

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

    /** La nota que escribió un oficial; nulo si no hay o si es una frase automática del sistema. */
    public String notaPropia(String remarks) {
        if (remarks == null) return null;
        String es = nota(remarks);
        return !es.equals(remarks) && remarks.indexOf(": ") < 0 ? null : es;
    }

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

    /** Jerarquia para ordenar (0 = mayor). La base no guarda el orden; un rango nuevo va al final. */
    public int ordenRango(String codigo) {
        int i = JERARQUIA.indexOf(codigo);
        return i < 0 ? JERARQUIA.size() : i;
    }

    private static final java.util.List<String> JERARQUIA = java.util.List.of(
            "COMMANDER", "CAPTAIN", "LIEUTENANT", "SERGEANT", "SUBOFFICER_1", "SUBOFFICER_2", "SUBOFFICER");

    /** «PROSECUTOR_OFFICE_07» se muestra como «Fiscalía 07»; un nombre ya escrito se deja igual. */
    public String fiscalia(String codigo) {
        return nombreFiscalia(codigo);
    }

    static String nombreFiscalia(String codigo) {
        return codigo != null && codigo.startsWith("PROSECUTOR_OFFICE_")
                ? "Fiscalía " + codigo.substring("PROSECUTOR_OFFICE_".length()) : codigo;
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
        Modalidad m = codigo == null ? null : MODALIDADES.get(codigo);
        if (m == null && codigo != null) {
            String clave = java.text.Normalizer.normalize(codigo, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                    .trim().toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
            m = MODALIDADES.get(ALIAS.getOrDefault(clave, clave));
        }
        return m != null ? m : new Modalidad(codigo, ICONO_OTRA, COLOR_OTRA);
    }

    public String colorModalidad(String icono) {
        return MODALIDADES.values().stream().filter(m -> m.icono().equals(icono)).map(Modalidad::color)
                .findFirst().orElse(COLOR_OTRA);
    }

    /** Las modalidades conocidas, por código (el mapa del analista genera con esto sus iconos). */
    public Map<String, Modalidad> modalidadesConocidas() {
        return new java.util.TreeMap<>(MODALIDADES);
    }

    /** Mismo icono y tono para el indicador del Inicio y para el filtro de la bandeja de la misma etapa. */
    public Indicador indicador(String clave) {
        return switch (clave == null ? "" : clave) {
            case "OBSERVED" -> new Indicador("circle-alert", "rojo");
            case "PENDING_ACTION" -> new Indicador("clipboard-list", "rojo");
            case "WAITING_VALIDATION" -> new Indicador("clock", "azul");
            case "REGISTERED" -> new Indicador("file-text", "azul");
            case "VALIDATED_BY_STATION" -> new Indicador("user-plus", "ambar");
            case "HAS_REQUEST" -> new Indicador("gavel", "ambar");
            case "IN_PROGRESS", "UNDER_INVESTIGATION" -> new Indicador("user-round-search", "oro");
            case "INTERVENTION_SCHEDULED" -> new Indicador("calendar-clock", "azul");
            case "REFERRED_TO_PROSECUTOR" -> new Indicador("gavel", "azul");
            case "RESOLVED" -> new Indicador("circle-check", "verde");
            case "CLOSED" -> new Indicador("folder-open", "gris");
            case "ACTIVE" -> new Indicador("clipboard-list", "verde");
            case "ARCHIVED" -> new Indicador("folder-open", "gris");
            case "MODALIDAD" -> new Indicador("chart-column", "oro");
            case "MAXIMO" -> new Indicador("map-pinned", "rojo");
            case "PERIODO" -> new Indicador("calendar-days", "azul");
            case "TENDENCIA" -> new Indicador("chart-column", "verde");
            case "SECTORES" -> new Indicador("map-pinned", "azul");
            case "OFICIALES" -> new Indicador("users", "azul");
            case "COMISARIAS" -> new Indicador("shield-user", "oro");
            case "CATALOGOS" -> new Indicador("database", "verde");
            default -> new Indicador("inbox", "verde");
        };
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
