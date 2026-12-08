package pe.edu.unmsm.sigdae.web;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/** Periodo elegido por el analista (días de Lima) y su periodo anterior equivalente. */
public enum Periodo {
    ANIO("anio", "Último año", 365),
    D90("90d", "Últimos 90 días", 90),
    TODO("todo", "Todo el periodo", 0);

    private final String codigo;
    private final String texto;
    private final int dias;

    Periodo(String codigo, String texto, int dias) {
        this.codigo = codigo;
        this.texto = texto;
        this.dias = dias;
    }

    public String codigo() { return codigo; }
    public String texto() { return texto; }

    public static Periodo de(String codigo) {
        for (Periodo p : values()) {
            if (p.codigo.equals(codigo)) return p;
        }
        return ANIO;
    }

    /** Los anteriores son nulos cuando no hay periodo anterior equivalente («Todo el periodo»). */
    public record Rango(LocalDate desde, LocalDate hasta, LocalDate antesDesde, LocalDate antesHasta) {
        private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        public boolean hayAnterior() { return antesDesde != null; }
        public String texto() { return desde.format(DIA) + " al " + hasta.format(DIA); }
        public String textoAnterior() { return hayAnterior() ? antesDesde.format(DIA) + " al " + antesHasta.format(DIA) : null; }
        public long dias() { return ChronoUnit.DAYS.between(desde, hasta) + 1; }
    }

    /** @param primera fecha de la primera denuncia registrada: es el inicio de «Todo el periodo». */
    public Rango rango(LocalDate hoy, LocalDate primera) {
        if (this == TODO) {
            return new Rango(primera == null ? hoy : primera, hoy, null, null);
        }
        LocalDate desde = hoy.minusDays(dias - 1L);
        return new Rango(desde, hoy, desde.minusDays(dias), desde.minusDays(1));
    }
}
