package pe.edu.unmsm.sigdae.web;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Cálculos del analista. Funciones puras, probadas contra valores hechos a mano (EstadisticaTest). */
public final class Estadistica {

    private Estadistica() { }

    /** Recta y = intercepto + pendiente·x ajustada sobre x = 0, 1, …, n−1. */
    public record Recta(int n, double pendiente, double intercepto, double r2, double errorEstandar, double mediaX, double sxx) {
        public double valor(double x) { return intercepto + pendiente * x; }

        /**
         * Semiancho del intervalo de predicción al 95 % en x:
         * 1,96 · s · √(1 + 1/n + (x − x̄)² / Sxx), con s el error estándar de los residuos.
         */
        public double margen(double x) {
            return 1.96 * errorEstandar * Math.sqrt(1 + 1.0 / n + (x - mediaX) * (x - mediaX) / sxx);
        }
    }

    /**
     * Mínimos cuadrados: b = Sxy / Sxx; a = ȳ − b·x̄; R² = 1 − SCresidual / SCtotal;
     * s = √(SCresidual / (n − 2)). Devuelve nulo con menos de 3 puntos (no hay residuos que medir).
     * Si todos los y son iguales, la recta es exacta (R² = 1).
     */
    public static Recta regresion(double[] y) {
        int n = y.length;
        if (n < 3) return null;
        double mx = (n - 1) / 2.0, my = media(y), sxx = 0, sxy = 0, total = 0;
        for (int i = 0; i < n; i++) {
            sxx += (i - mx) * (i - mx);
            sxy += (i - mx) * (y[i] - my);
            total += (y[i] - my) * (y[i] - my);
        }
        double b = sxy / sxx, a = my - b * mx, residual = 0;
        for (int i = 0; i < n; i++) {
            double e = y[i] - (a + b * i);
            residual += e * e;
        }
        return new Recta(n, b, a, total == 0 ? 1 : 1 - residual / total, Math.sqrt(residual / (n - 2)), mx, sxx);
    }

    /** Media móvil simple hacia atrás: m(i) = (y(i−v+1) + … + y(i)) / v. Nula hasta tener v valores. */
    public static List<Double> mediaMovil(double[] y, int ventana) {
        List<Double> r = new ArrayList<>();
        double suma = 0;
        for (int i = 0; i < y.length; i++) {
            suma += y[i];
            if (i >= ventana) suma -= y[i - ventana];
            r.add(i >= ventana - 1 ? suma / ventana : null);
        }
        return r;
    }

    /** μ = Σy / n (0 si no hay datos). */
    public static double media(double[] y) {
        return y.length == 0 ? 0 : Arrays.stream(y).sum() / y.length;
    }

    /** Desviación estándar poblacional σ = √(Σ(y − μ)² / n): los 400 sectores son toda la población, no una muestra. */
    public static double desviacion(double[] y) {
        if (y.length == 0) return 0;
        double m = media(y), s = 0;
        for (double v : y) s += (v - m) * (v - m);
        return Math.sqrt(s / y.length);
    }

    /** Cuantil p (0 a 1) con interpolación lineal: posición h = (n − 1)·p sobre los datos ordenados (tipo 7). */
    public static double cuantil(double[] ordenados, double p) {
        if (ordenados.length == 0) return 0;
        double h = (ordenados.length - 1) * p;
        int i = (int) Math.floor(h);
        return i + 1 < ordenados.length ? ordenados[i] + (h - i) * (ordenados[i + 1] - ordenados[i]) : ordenados[i];
    }

    /** Una clase del mapa de calor: valores de {@code min} a {@code max} y cuántos sectores caen en ella. */
    public record Clase(long min, long max, int sectores) { }

    /**
     * Clases del mapa de calor sobre los valores positivos (el cero va aparte, en gris).
     * 1) Si hay k valores distintos o menos, una clase por valor.
     * 2) Si no, cuantiles: cortes en p = i/k. 3) Si los empates dejan menos de 5 clases (datos casi uniformes),
     * los cuantiles se toman sobre los valores distintos, para que las diferencias sigan viéndose.
     */
    public static List<Clase> clases(long[] valores, int k) {
        long[] v = Arrays.stream(valores).filter(x -> x > 0).sorted().toArray();
        if (v.length == 0) return List.of();
        long[] distintos = Arrays.stream(v).distinct().toArray();
        long[] topes;
        if (distintos.length <= k) {
            topes = distintos;
        } else {
            topes = cortes(v, k);
            if (topes.length < 5) topes = cortes(distintos, k);
        }
        List<Clase> r = new ArrayList<>();
        int i = 0;
        for (long tope : topes) {
            int desde = i;
            while (i < v.length && v[i] <= tope) i++;
            if (i > desde) r.add(new Clase(v[desde], v[i - 1], i - desde));
        }
        return r;
    }

    private static long[] cortes(long[] ordenados, int k) {
        double[] d = Arrays.stream(ordenados).asDoubleStream().toArray();
        long[] t = new long[k];
        for (int i = 1; i <= k; i++) {
            t[i - 1] = (long) Math.floor(cuantil(d, (double) i / k));
        }
        return Arrays.stream(t).distinct().toArray();
    }

    /** Valor crítico de t (dos colas, 95 %) para {@code gl} grados de libertad. */
    public static double tCritico(int gl) {
        double[] t = {12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228, 2.201, 2.179, 2.160, 2.145, 2.131,
                2.120, 2.110, 2.101, 2.093, 2.086, 2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042};
        if (gl < 1) return Double.POSITIVE_INFINITY;
        if (gl <= 30) return t[gl - 1];
        return gl <= 40 ? 2.021 : gl <= 60 ? 2.000 : gl <= 120 ? 1.980 : 1.960;
    }

    /**
     * La tendencia en palabras. Hay alza o baja solo si se cumplen las dos cosas:
     * 1) la pendiente es significativa al 95 %: |b| / (s / √Sxx) > t crítico con n − 2 grados de libertad;
     * 2) es apreciable: el cambio acumulado |b·(n − 1)| llega al 2 % del promedio.
     * En otro caso, «Estable». Nulo si no hay recta.
     */
    public static String sentido(Recta r, double promedio) {
        if (r == null) return null;
        double errorB = r.errorEstandar() / Math.sqrt(r.sxx());
        boolean significativa = errorB == 0 ? r.pendiente() != 0 : Math.abs(r.pendiente()) / errorB > tCritico(r.n() - 2);
        boolean apreciable = promedio > 0 && Math.abs(r.pendiente() * (r.n() - 1)) / promedio >= 0.02;
        return significativa && apreciable ? (r.pendiente() > 0 ? "Al alza" : "A la baja") : "Estable";
    }

    /** Puntaje z = (x − μ) / σ (0 si σ = 0). Se considera atípico |z| > 2. */
    public static double z(double x, double media, double desviacion) {
        return desviacion == 0 ? 0 : (x - media) / desviacion;
    }
}
