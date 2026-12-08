package pe.edu.unmsm.sigdae.web;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Division;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;

/** Cifras de los graficos del administrador, calculadas con lo que la aplicacion ya tiene en memoria. */
public final class AnalisisAdmin {

    private AnalisisAdmin() { }

    /** Tope de casos activos por detective (RN11, pkg_complaint_rules.max_active_cases). */
    public static final int TOPE_CASOS = 10;

    /** Un color por division, con contraste suficiente para texto blanco; el numero acompana siempre al color. */
    private static final String[] COLORES = {"#1F6FB2", "#C2410C", "#13805F", "#7B3FA0", "#8A5C00", "#B4235A",
            "#0E7490", "#4D6B12", "#4C51BF", "#8B4A2B", "#475569"};

    public record DivisionColor(long id, String nombre, String numero, String color) { }

    public static List<DivisionColor> divisiones(List<Division> divisiones) {
        List<DivisionColor> r = new ArrayList<>();
        for (int i = 0; i < divisiones.size(); i++) {
            Division d = divisiones.get(i);
            String cola = d.nombre().replaceAll("^.*?(\\d+)\\s*$", "$1");
            r.add(new DivisionColor(d.id(), d.nombre(), cola.matches("\\d+") ? cola : String.format("%02d", i + 1),
                    COLORES[i % COLORES.length]));
        }
        return r;
    }

    // ---- barras de reparto ------------------------------------------------------------------------------------------
    /** Barra con valor y porcentaje; {@code ancho} es proporcional al mayor. */
    public record Barra(String texto, long total, String valor, String porcentaje, double ancho, String color, String href) { }

    public static List<Barra> barras(List<Item> items, Function<Item, String> texto, Function<Item, String> color,
                                     Function<Item, String> href, Comparator<Item> orden) {
        long max = items.stream().mapToLong(Item::enUso).max().orElse(0);
        long total = items.stream().mapToLong(Item::enUso).sum();
        return items.stream().sorted(orden).map(i -> new Barra(texto.apply(i), i.enUso(), miles(i.enUso()),
                porcentaje(i.enUso(), total), max == 0 ? 0 : Math.round(1000.0 * i.enUso() / max) / 10.0,
                color.apply(i), href == null ? null : href.apply(i))).toList();
    }

    /** Piramide de rangos: el ancho va en escala de raiz cuadrada para que los rangos pequenos se vean. */
    public static List<Barra> piramide(List<Item> rangos, Function<String, String> nombre,
                                       java.util.function.ToIntFunction<String> orden) {
        long max = rangos.stream().mapToLong(Item::enUso).max().orElse(0);
        long total = rangos.stream().mapToLong(Item::enUso).sum();
        return rangos.stream().sorted(Comparator.comparingInt(i -> orden.applyAsInt(i.nombre())))
                .map(i -> new Barra(nombre.apply(i.nombre()), i.enUso(), miles(i.enUso()), porcentaje(i.enUso(), total),
                        i.enUso() == 0 ? 0 : Math.max(2, Math.round(1000.0 * Math.sqrt((double) i.enUso() / max)) / 10.0),
                        "#2B63A6", "/admin/personal?vista=todos&rango=" + i.id()))
                .toList();
    }

    // ---- anillos ----------------------------------------------------------------------------------------------------
    /** Anillo de dos partes; {@code parte} es el porcentaje (0 a 100) que se pinta. */
    public record Anillo(long si, long no, double parte, String siPct, String noPct) { }

    public static Anillo anillo(long si, long no) {
        long total = si + no;
        return new Anillo(si, no, total == 0 ? 0 : Math.round(1000.0 * si / total) / 10.0,
                porcentaje(si, total), porcentaje(no, total));
    }

    // ---- mapa de calor division x especialidad ------------------------------------------------------------------------
    public record Celda(long total, double intensidad, String titulo, String href) { }

    public record FilaCalor(DivisionColor division, long comisarias, long total, List<Celda> celdas) { }

    public record Calor(List<String> especialidades, List<FilaCalor> filas, List<Long> totales, long total, long max) { }

    public static Calor calor(List<Oficial> oficiales, List<Comisaria> comisarias, List<DivisionColor> divisiones,
                              List<Item> especialidades, Function<String, String> nombre) {
        List<Item> columnas = especialidades.stream().sorted(Comparator.comparingLong(Item::enUso).reversed()
                .thenComparingLong(Item::id)).toList();
        Map<Long, Long> divisionDe = new HashMap<>();
        Map<Long, Long> comisariasDe = new HashMap<>();
        for (Comisaria c : comisarias) {
            divisionDe.put(c.id(), c.divisionId());
            comisariasDe.merge(c.divisionId(), 1L, Long::sum);
        }
        Map<String, Long> cuenta = new HashMap<>();
        for (Oficial o : oficiales) {
            cuenta.merge(divisionDe.get(o.comisariaId()) + "|" + o.especialidadId(), 1L, Long::sum);
        }
        long max = cuenta.values().stream().mapToLong(Long::longValue).max().orElse(0);
        List<FilaCalor> filas = new ArrayList<>();
        for (DivisionColor d : divisiones) {
            List<Celda> celdas = new ArrayList<>();
            long total = 0;
            for (Item e : columnas) {
                long n = cuenta.getOrDefault(d.id() + "|" + e.id(), 0L);
                total += n;
                celdas.add(new Celda(n, max == 0 ? 0 : Math.round(100.0 * n / max) / 100.0,
                        d.nombre() + ", " + nombre.apply(e.nombre()) + ": " + miles(n) + (n == 1 ? " oficial" : " oficiales"),
                        null));
            }
            filas.add(new FilaCalor(d, comisariasDe.getOrDefault(d.id(), 0L), total, celdas));
        }
        List<Long> totales = new ArrayList<>();
        for (int i = 0; i < columnas.size(); i++) {
            int columna = i;
            totales.add(filas.stream().mapToLong(f -> f.celdas().get(columna).total()).sum());
        }
        return new Calor(columnas.stream().map(e -> nombre.apply(e.nombre())).toList(), filas, totales,
                filas.stream().mapToLong(FilaCalor::total).sum(), max);
    }

    // ---- histograma de casos activos por detective --------------------------------------------------------------------
    public record Columna(int casos, long detectives, double alto) { }

    /** Detective: activo, especialidad Investigacion y no comisario (el mismo criterio que list_detectives). */
    public record Histograma(List<Columna> columnas, long detectives, String promedio, long enTope, long sobreTope) { }

    public static Histograma histograma(List<Oficial> oficiales) {
        long[] n = new long[TOPE_CASOS + 1];
        long total = 0, casos = 0, sobre = 0;
        for (Oficial o : oficiales) {
            if (!"ACTIVE".equals(o.estado()) || !"INVESTIGATION".equals(o.especialidad()) || "COMMANDER".equals(o.rango())) {
                continue;
            }
            total++;
            casos += o.casosActivos();
            if (o.casosActivos() > TOPE_CASOS) {
                sobre++;
            } else {
                n[(int) o.casosActivos()]++;
            }
        }
        long max = 0;
        for (long v : n) {
            max = Math.max(max, v);
        }
        List<Columna> columnas = new ArrayList<>();
        for (int i = 0; i <= TOPE_CASOS; i++) {
            columnas.add(new Columna(i, n[i], max == 0 ? 0 : Math.round(1000.0 * n[i] / max) / 10.0));
        }
        return new Histograma(columnas, total, total == 0 ? "—" : decimal((double) casos / total), n[TOPE_CASOS], sobre);
    }

    // ---- formato ------------------------------------------------------------------------------------------------------
    static String miles(long n) {
        return String.format(Locale.US, "%,d", n).replace(',', '.');
    }

    static String decimal(double v) {
        return String.format(Locale.US, "%.1f", v).replace('.', ',');
    }

    static String porcentaje(long parte, long total) {
        if (total == 0) {
            return "0 %";
        }
        double p = 100.0 * parte / total;
        return parte > 0 && p < 0.1 ? "<0,1 %" : decimal(p) + " %";
    }
}
