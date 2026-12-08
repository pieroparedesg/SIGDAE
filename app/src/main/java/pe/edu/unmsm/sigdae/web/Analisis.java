package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.mapa.FiltroMapa;
import pe.edu.unmsm.sigdae.mapa.MapaRepository;
import pe.edu.unmsm.sigdae.mapa.Resultados.Conteo;
import pe.edu.unmsm.sigdae.mapa.Resultados.Poligono;

/**
 * Análisis del analista (Inicio, Reportes y ficha de sector). Todo sale de las funciones que ya existen en
 * pkg_crime_analytics, repetidas con distintos rangos de fechas; los cálculos se hacen aquí. Las respuestas se
 * guardan 5 minutos y las series piden hasta 3 a la vez (el pool del rol tiene 4 conexiones).
 */
@Component
public class Analisis {

    private static final long VIGENCIA_MS = 5 * 60_000;
    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter SEMANA = DateTimeFormatter.ofPattern("d MMM", ES);
    private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMM yy", ES);
    static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Un tramo de la serie: {@code completo} = entero dentro del periodo y con la carga de datos ya hecha. */
    public record Tramo(LocalDate inicio, LocalDate fin, String etiqueta, long total, long[] porModalidad, boolean completo) { }

    public record Proyeccion(String etiqueta, double valor, double bajo, double alto) { }

    /** La serie con su regresión, media móvil y proyección. {@code recta} nula = datos insuficientes. */
    public record Tendencia(String unidad, List<Tramo> tramos, Estadistica.Recta recta, Integer desdeRecta, Integer hastaRecta,
                            List<Double> mediaMovil, int ventana, List<Proyeccion> proyeccion, LocalDate finCarga,
                            String aviso, String titulo) { }

    public record Variacion(long actual, Long antes) {
        public Long diferencia() { return antes == null ? null : actual - antes; }
        /** Porcentaje sobre el periodo anterior; nulo si no hay anterior o fue 0 (no se puede dividir). */
        public Long porcentaje() { return antes == null || antes == 0 ? null : Math.round((actual - antes) * 100.0 / antes); }
    }

    public record Fila(long id, String codigo, String texto, String color, Variacion v, double pct) { }

    public record Sector(int puesto, long id, String nombre, Variacion v) { }

    private record Guardado(long hasta, Object valor) { }

    private final MapaRepository mapa;
    private final Etiquetas etiquetas;
    private final Map<String, Guardado> memoria = new ConcurrentHashMap<>();
    private final ExecutorService hilos = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "sigdae-analisis");
        t.setDaemon(true);
        return t;
    });

    public Analisis(MapaRepository mapa, Etiquetas etiquetas) {
        this.mapa = mapa;
        this.etiquetas = etiquetas;
    }

    @FunctionalInterface
    private interface Consulta<T> {
        T leer() throws SQLException;
    }

    @SuppressWarnings("unchecked")
    private <T> T guardada(String clave, Consulta<T> c) throws SQLException {
        Guardado g = memoria.get(clave);
        if (g != null && g.hasta() > System.currentTimeMillis()) return (T) g.valor();
        T v = c.leer();
        if (memoria.size() > 2000) memoria.clear();
        memoria.put(clave, new Guardado(System.currentTimeMillis() + VIGENCIA_MS, v));
        return v;
    }

    private Object[] totales(FiltroMapa f) throws SQLException {
        return guardada("t" + f, () -> mapa.totales(f));
    }

    private Map<Long, Long> sectores(FiltroMapa f) throws SQLException {
        return guardada("s" + f, () -> mapa.conteosPorSector(f));
    }

    private List<Conteo> modalidadesDe(FiltroMapa f) throws SQLException {
        return guardada("m" + f, () -> mapa.porModalidad(f));
    }

    private List<Conteo> estadosDe(FiltroMapa f) throws SQLException {
        return guardada("e" + f, () -> mapa.porEstado(f));
    }

    private Map<Long, String> nombres() throws SQLException {
        return guardada("n", () -> mapa.poligonos().stream().collect(Collectors.toMap(Poligono::id, Poligono::nombre)));
    }

    private static FiltroMapa entre(LocalDate desde, LocalDate hasta) {
        return new FiltroMapa(null, null, desde, hasta, null);
    }

    public static LocalDate hoy() { return LocalDate.now(Relativo.LIMA); }

    public LocalDate primera() throws SQLException {
        LocalDateTime p = (LocalDateTime) totales(entre(null, null))[1];
        return p == null ? null : p.toLocalDate();
    }

    public Periodo.Rango rango(Periodo p) throws SQLException {
        return p.rango(hoy(), primera());
    }

    public long total(LocalDate desde, LocalDate hasta) throws SQLException {
        return (Long) totales(entre(desde, hasta))[0];
    }

    /**
     * Fin de la carga de datos: el último registro antes del primer hueco de 3 semanas seguidas sin denuncias en las
     * últimas 26 semanas. Nulo si no hay hueco.
     */
    public LocalDate finCarga() throws SQLException {
        LocalDate lunes = hoy().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<Callable<Long>> tareas = new ArrayList<>();
        for (int s = 26; s >= 1; s--) {
            LocalDate ini = lunes.minusWeeks(s);
            tareas.add(() -> total(ini, ini.plusDays(6)));
        }
        List<Long> semanas = enParalelo(tareas);
        for (int i = 0; i + 2 < semanas.size(); i++) {
            if (semanas.get(i) == 0 && semanas.get(i + 1) == 0 && semanas.get(i + 2) == 0) {
                LocalDateTime u = (LocalDateTime) totales(entre(null, lunes.minusWeeks(26L - i).minusDays(1)))[2];
                return u == null ? null : u.toLocalDate();
            }
        }
        return null;
    }

    private <T> List<T> enParalelo(List<Callable<T>> tareas) throws SQLException {
        try {
            List<T> r = new ArrayList<>();
            for (Future<T> f : hilos.invokeAll(tareas)) r.add(f.get());
            return r;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Consulta interrumpida", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof SQLException s) throw s;
            throw new SQLException("No se pudo completar la consulta", e.getCause());
        }
    }

    /** Códigos de las modalidades, en el orden de {@link Tramo#porModalidad()}. */
    public List<Conteo> catalogoModalidades() throws SQLException {
        return modalidadesDe(entre(null, null));
    }

    /**
     * Denuncias por semana (lunes a domingo) o por mes, entre {@code r.desde} y {@code r.hasta}, con los filtros.
     * Una llamada a summary_by_modality por tramo: de ella salen el total y el desglose por modalidad.
     */
    private List<Tramo> tramos(Periodo.Rango r, boolean porMes, Long sector, String estado, LocalDate finCarga) throws SQLException {
        List<LocalDate> inicios = new ArrayList<>();
        LocalDate ini = porMes ? r.desde().withDayOfMonth(1) : r.desde().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (; !ini.isAfter(r.hasta()); ini = porMes ? ini.plusMonths(1) : ini.plusWeeks(1)) inicios.add(ini);
        List<Callable<List<Conteo>>> tareas = new ArrayList<>();
        for (LocalDate i : inicios) {
            LocalDate fin = porMes ? i.plusMonths(1).minusDays(1) : i.plusDays(6);
            FiltroMapa f = new FiltroMapa(null, estado, i.isBefore(r.desde()) ? r.desde() : i,
                    fin.isAfter(r.hasta()) ? r.hasta() : fin, sector);
            tareas.add(() -> modalidadesDe(f));
        }
        List<List<Conteo>> filas = enParalelo(tareas);
        List<Tramo> t = new ArrayList<>();
        for (int k = 0; k < inicios.size(); k++) {
            LocalDate i = inicios.get(k), fin = porMes ? i.plusMonths(1).minusDays(1) : i.plusDays(6);
            long[] mods = filas.get(k).stream().mapToLong(Conteo::total).toArray();
            t.add(new Tramo(i, fin, (porMes ? i.format(MES) : i.format(SEMANA)).replace(".", ""), Arrays.stream(mods).sum(), mods,
                    completo(i, fin, r, finCarga)));
        }
        return t;
    }

    /** Un tramo sirve para la tendencia si está entero dentro del periodo, ya terminó y la carga llegaba hasta su fin. */
    static boolean completo(LocalDate inicio, LocalDate fin, Periodo.Rango r, LocalDate finCarga) {
        return !inicio.isBefore(r.desde()) && fin.isBefore(r.hasta())
                && (finCarga == null || !fin.isAfter(finCarga.plusDays(1)));
    }

    public Tendencia tendencia(Periodo.Rango r, boolean porMes) throws SQLException {
        LocalDate fin = finCarga();
        return calcular(tramos(r, porMes, null, null, fin), porMes, r, fin, fin != null && fin.isBefore(r.hasta())
                ? total(fin.plusDays(1), r.hasta()) : 0);
    }

    /** Regresión y media móvil solo sobre los tramos completos y seguidos (los demás no se ajustan). */
    static Tendencia calcular(List<Tramo> tramos, boolean porMes, Periodo.Rango r, LocalDate finCarga, long despues) {
        int a = 0;
        while (a < tramos.size() && !tramos.get(a).completo()) a++;
        int b = a;
        while (b < tramos.size() && tramos.get(b).completo()) b++;
        double[] y = tramos.subList(a, b).stream().mapToDouble(Tramo::total).toArray();
        boolean hayDatos = Arrays.stream(y).sum() > 0;
        Estadistica.Recta recta = hayDatos ? Estadistica.regresion(y) : null;
        int ventana = porMes ? 3 : 4;
        List<Double> movil = new ArrayList<>();
        for (int i = 0; i < a; i++) movil.add(null);
        movil.addAll(Estadistica.mediaMovil(y, ventana));
        while (movil.size() < tramos.size()) movil.add(null);
        List<Proyeccion> proyeccion = new ArrayList<>();
        if (recta != null) {
            LocalDate ultimo = tramos.get(b - 1).inicio();
            for (int h = 1; h <= (porMes ? 3 : 4); h++) {
                LocalDate i = porMes ? ultimo.plusMonths(h) : ultimo.plusWeeks(h);
                double x = y.length - 1 + h, v = recta.valor(x), m = recta.margen(x);
                proyeccion.add(new Proyeccion((porMes ? i.format(MES) : i.format(SEMANA)).replace(".", ""),
                        Math.max(0, v), Math.max(0, v - m), Math.max(0, v + m)));
            }
        }
        String unidad = porMes ? "mes" : "semana";
        String aviso = null;
        if (finCarga != null && finCarga.isBefore(r.hasta())) {
            aviso = "Datos incompletos: la carga de datos termina el " + finCarga.format(DIA)
                    + (despues > 0 ? " y después solo hay " + despues + (despues == 1 ? " registro" : " registros") : "")
                    + (recta == null ? "." : ". La tendencia se calcula del " + tramos.get(a).inicio().format(DIA)
                    + " al " + tramos.get(b - 1).fin().format(DIA) + ".");
        }
        return new Tendencia(unidad, tramos, recta, recta == null ? null : a, recta == null ? null : b - 1, movil, ventana,
                proyeccion, finCarga, aviso, titulo(recta, y, unidad));
    }

    /** El título dice lo que muestra el ajuste: con R² menor de 0,3 la recta no explica la serie. */
    static String titulo(Estadistica.Recta recta, double[] y, String unidad) {
        if (recta == null) return "Sin datos suficientes para estimar una tendencia";
        double media = Estadistica.media(y), cambio = media == 0 ? 0 : recta.pendiente() / media;
        if (Math.abs(cambio) < 0.005) return "Las denuncias se mantienen estables";
        if (recta.r2() < 0.3) return "Sin una tendencia lineal clara en las denuncias";
        return recta.pendiente() > 0 ? "Las denuncias van en aumento" : "Las denuncias van a la baja";
    }

    /** Total del periodo frente al anterior equivalente. */
    public Variacion variacion(Periodo.Rango r) throws SQLException {
        return new Variacion(total(r.desde(), r.hasta()), r.hayAnterior() ? total(r.antesDesde(), r.antesHasta()) : null);
    }

    public List<Fila> modalidades(Periodo.Rango r) throws SQLException {
        List<Conteo> actual = modalidadesDe(entre(r.desde(), r.hasta()));
        Map<Long, Long> antes = r.hayAnterior() ? porId(modalidadesDe(entre(r.antesDesde(), r.antesHasta()))) : null;
        long suma = actual.stream().mapToLong(Conteo::total).sum();
        return actual.stream().sorted(Comparator.comparingLong(Conteo::total).reversed()).map(c -> {
            Etiquetas.Modalidad m = etiquetas.modalidad(c.codigo());
            return new Fila(c.id(), c.codigo(), m.texto(), etiquetas.colorModalidad(m.icono()),
                    new Variacion(c.total(), antes == null ? null : antes.getOrDefault(c.id(), 0L)),
                    suma == 0 ? 0 : c.total() * 100.0 / suma);
        }).toList();
    }

    /** Estados en el orden del flujo (el del catálogo: registrada … archivada). */
    public List<Fila> estados(Periodo.Rango r) throws SQLException {
        List<Conteo> actual = estadosDe(entre(r.desde(), r.hasta()));
        long suma = actual.stream().mapToLong(Conteo::total).sum();
        return actual.stream().sorted(Comparator.comparingLong(Conteo::id)).map(c -> {
            Etiquetas.Estado e = etiquetas.estado(c.codigo());
            return new Fila(c.id(), c.codigo(), e.texto(), e.color(), new Variacion(c.total(), null),
                    suma == 0 ? 0 : c.total() * 100.0 / suma);
        }).toList();
    }

    private static Map<Long, Long> porId(List<Conteo> l) {
        return l.stream().collect(Collectors.toMap(Conteo::id, Conteo::total));
    }

    /** Todos los sectores con su total del periodo y del anterior, de más a menos denuncias. */
    public List<Sector> sectores(Periodo.Rango r) throws SQLException {
        return ordenar(sectores(entre(r.desde(), r.hasta())),
                r.hayAnterior() ? sectores(entre(r.antesDesde(), r.antesHasta())) : null, nombres());
    }

    static List<Sector> ordenar(Map<Long, Long> actual, Map<Long, Long> antes, Map<Long, String> nombres) {
        List<Sector> s = actual.entrySet().stream()
                .map(e -> new Sector(0, e.getKey(), nombres.getOrDefault(e.getKey(), "Sector " + e.getKey()),
                        new Variacion(e.getValue(), antes == null ? null : antes.getOrDefault(e.getKey(), 0L))))
                .sorted(Comparator.comparingLong((Sector x) -> x.v().actual()).reversed().thenComparing(Sector::nombre))
                .toList();
        List<Sector> r = new ArrayList<>();
        for (Sector x : s) r.add(new Sector(r.size() + 1, x.id(), x.nombre(), x.v()));
        return r;
    }

    /** Modalidad × estado: para cada estado (en orden de flujo), las denuncias de cada modalidad. */
    public List<Map<String, Object>> modalidadPorEstado(Periodo.Rango r, List<Fila> modalidades) throws SQLException {
        List<Callable<List<Conteo>>> tareas = new ArrayList<>();
        for (Fila m : modalidades) {
            FiltroMapa f = new FiltroMapa(m.id(), null, r.desde(), r.hasta(), null);
            tareas.add(() -> estadosDe(f));
        }
        List<List<Conteo>> porModalidad = enParalelo(tareas);
        List<Map<String, Object>> filas = new ArrayList<>();
        for (Fila e : estados(r)) {
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("estado", e.texto());
            fila.put("valores", porModalidad.stream().map(l -> porId(l).getOrDefault(e.id(), 0L)).toList());
            filas.add(fila);
        }
        return filas;
    }

    /** Serie mensual corta de un sector para la ficha del mapa (como mucho 24 meses). */
    public List<Tramo> serieSector(long sector, LocalDate desde, LocalDate hasta, Long modalidad, String estado) throws SQLException {
        LocalDate h = hasta == null ? hoy() : hasta;
        LocalDate d = desde == null ? primera() : desde;
        if (d == null) return List.of();
        if (d.isBefore(h.minusMonths(23).withDayOfMonth(1))) d = h.minusMonths(23).withDayOfMonth(1);
        List<Tramo> t = tramos(new Periodo.Rango(d, h, null, null), true, sector, estado, finCarga());
        if (modalidad == null) return t;
        List<Long> ids = catalogoModalidades().stream().map(Conteo::id).toList();
        int i = ids.indexOf(modalidad);
        return t.stream().map(x -> new Tramo(x.inicio(), x.fin(), x.etiqueta(), i < 0 ? 0 : x.porModalidad()[i],
                x.porModalidad(), x.completo())).toList();
    }

    /** Un tramo del histograma: sectores con entre {@code min} y {@code max} denuncias. */
    public record Barra(long min, long max, int sectores) { }

    public record Distribucion(List<Barra> barras, double media, double desviacion, List<Sector> atipicos, int totalAtipicos) { }

    static Distribucion distribucion(List<Sector> sectores) {
        double[] v = sectores.stream().mapToDouble(s -> s.v().actual()).toArray();
        double media = Estadistica.media(v), sd = Estadistica.desviacion(v);
        List<Barra> barras = new ArrayList<>();
        if (v.length > 0) {
            long min = (long) Arrays.stream(v).min().orElse(0), max = (long) Arrays.stream(v).max().orElse(0);
            long ancho = Math.max(1, (long) Math.ceil((max - min + 1) / 20.0));   // 20 tramos como mucho
            for (long i = min; i <= max; i += ancho) {
                long a = i, b = i + ancho - 1;
                barras.add(new Barra(a, b, (int) Arrays.stream(v).filter(x -> x >= a && x <= b).count()));
            }
        }
        List<Sector> atipicos = sectores.stream().filter(s -> Math.abs(Estadistica.z(s.v().actual(), media, sd)) > 2).toList();
        return new Distribucion(barras, media, sd, atipicos.stream().limit(12).toList(), atipicos.size());
    }
}
