package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.mapa.FiltroMapa;
import pe.edu.unmsm.sigdae.mapa.MapaRepository;
import pe.edu.unmsm.sigdae.mapa.Resultados.Conteo;
import pe.edu.unmsm.sigdae.mapa.Resultados.Poligono;

/**
 * Indicadores del analista (Inicio y Reportes). Todo sale de pkg_crime_analytics, repitiendo las mismas consultas con
 * distintos rangos de fechas (días de Lima): no hay consultas nuevas.
 */
@Component
public class IndicadoresAnalista {

    /** Largo de cada periodo comparado. */
    public static final int DIAS = 90;
    public static final int SEMANAS = 12;

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Un sector del ranking: denuncias del periodo y del anterior. */
    public record Puesto(int puesto, long sectorId, String sector, long actual, long anterior) {
        public long diferencia() { return actual - anterior; }
    }

    /** Un total con su porcentaje; {@code desfase} sitúa la porción en la dona (circunferencia de 100). */
    public record Parte(long id, String codigo, String texto, String color, long total, double pct, double desfase) {
        public long porcentaje() { return Math.round(pct); }
    }

    private final MapaRepository mapa;
    private final Etiquetas etiquetas;

    public IndicadoresAnalista(MapaRepository mapa, Etiquetas etiquetas) {
        this.mapa = mapa;
        this.etiquetas = etiquetas;
    }

    public static LocalDate hoy() { return LocalDate.now(Relativo.LIMA); }

    public static LocalDate desde() { return hoy().minusDays(DIAS - 1); }

    public static String rango(LocalDate desde, LocalDate hasta) {
        return "del " + desde.format(DIA) + " al " + hasta.format(DIA);
    }

    private static FiltroMapa entre(LocalDate desde, LocalDate hasta) {
        return new FiltroMapa(null, null, desde, hasta, null);
    }

    private long total(LocalDate desde, LocalDate hasta) throws SQLException {
        return (Long) mapa.totales(entre(desde, hasta))[0];
    }

    /** [últimos 90 días, 90 días anteriores]. */
    public long[] periodos() throws SQLException {
        return new long[] {total(desde(), hoy()), total(desde().minusDays(DIAS), desde().minusDays(1))};
    }

    /** Los sectores con más denuncias en el periodo, con las del periodo anterior. */
    public List<Puesto> ranking(int cuantos) throws SQLException {
        Map<Long, String> nombres = mapa.poligonos().stream().collect(Collectors.toMap(Poligono::id, Poligono::nombre));
        return ordenar(mapa.conteosPorSector(entre(desde(), hoy())),
                mapa.conteosPorSector(entre(desde().minusDays(DIAS), desde().minusDays(1))), nombres, cuantos);
    }

    static List<Puesto> ordenar(Map<Long, Long> actual, Map<Long, Long> anterior, Map<Long, String> nombres, int cuantos) {
        Comparator<Puesto> orden = Comparator.comparingLong(Puesto::actual).reversed()
                .thenComparing(Comparator.comparingLong(Puesto::diferencia).reversed())
                .thenComparing(Puesto::sector);
        List<Puesto> todos = actual.entrySet().stream().filter(e -> e.getValue() > 0)
                .map(e -> new Puesto(0, e.getKey(), nombres.getOrDefault(e.getKey(), "Sector " + e.getKey()),
                        e.getValue(), anterior.getOrDefault(e.getKey(), 0L)))
                .sorted(orden).limit(cuantos).toList();
        List<Puesto> r = new ArrayList<>();
        for (Puesto p : todos) {
            r.add(new Puesto(r.size() + 1, p.sectorId(), p.sector(), p.actual(), p.anterior()));
        }
        return r;
    }

    /** Denuncias de las últimas 12 semanas completas (lunes a domingo, Lima), la más antigua primero. */
    public List<Long> semanas() throws SQLException {
        LocalDate lunes = hoy().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Long> r = new ArrayList<>();
        for (int s = SEMANAS; s >= 1; s--) {
            r.add(total(lunes.minusWeeks(s), lunes.minusWeeks(s).plusDays(6)));
        }
        return r;
    }

    public List<Parte> porModalidad() throws SQLException {
        List<Conteo> filas = new ArrayList<>(mapa.porModalidad(entre(null, null)));
        filas.sort(Comparator.comparingLong(Conteo::total).reversed());
        return partes(filas, c -> etiquetas.modalidad(c).texto(),
                c -> etiquetas.colorModalidad(etiquetas.modalidad(c).icono()));
    }

    public List<Parte> porEstado() throws SQLException {
        // archivada y registrada comparten gris en el resto de la app: aquí se separan para que la dona se lea
        Map<String, String> aparte = new HashMap<>(Map.of("ARCHIVED", "#A8B3AE", "REGISTERED", "#C5A059"));
        return partes(mapa.porEstado(entre(null, null)), c -> etiquetas.estado(c).texto(),
                c -> aparte.getOrDefault(c, etiquetas.estado(c).color()));
    }

    static List<Parte> partes(List<Conteo> filas, java.util.function.UnaryOperator<String> texto,
                              java.util.function.UnaryOperator<String> color) {
        long suma = filas.stream().mapToLong(Conteo::total).sum();
        List<Parte> r = new ArrayList<>();
        double acumulado = 0;
        for (Conteo c : filas) {
            double pct = suma == 0 ? 0 : c.total() * 100.0 / suma;
            r.add(new Parte(c.id(), c.codigo(), texto.apply(c.codigo()), color.apply(c.codigo()), c.total(), pct,
                    25 - acumulado));
            acumulado += pct;
        }
        return r;
    }
}
