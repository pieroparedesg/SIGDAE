package pe.edu.unmsm.sigdae.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Valores calculados a mano. */
class EstadisticaTest {

    private static final double E = 1e-9;

    @Test
    void regresionDeCincoPuntos() {
        // x = 0..4, y = 2,4,5,4,5: x̄=2, ȳ=4, Sxx=10, Sxy=6 → b=0,6, a=2,8; SCres=2,4, SCtot=6 → R²=0,6
        Estadistica.Recta r = Estadistica.regresion(new double[] {2, 4, 5, 4, 5});
        assertEquals(0.6, r.pendiente(), E);
        assertEquals(2.8, r.intercepto(), E);
        assertEquals(0.6, r.r2(), E);
        assertEquals(Math.sqrt(0.8), r.errorEstandar(), E);
        // en x=5: 1,96·√0,8·√(1 + 1/5 + 9/10)
        assertEquals(1.96 * Math.sqrt(0.8) * Math.sqrt(2.1), r.margen(5), E);
    }

    @Test
    void regresionSinDatosSuficientesOConstante() {
        assertNull(Estadistica.regresion(new double[] {1, 2}));
        Estadistica.Recta plana = Estadistica.regresion(new double[] {7, 7, 7});
        assertEquals(0, plana.pendiente(), E);
        assertEquals(1, plana.r2(), E);
    }

    @Test
    void mediaMovilDeTres() {
        assertEquals(Arrays.asList(null, null, 2.0, 3.0, 4.0), Estadistica.mediaMovil(new double[] {1, 2, 3, 4, 5}, 3));
    }

    @Test
    void mediaYDesviacionPoblacional() {
        double[] v = {2, 4, 4, 4, 5, 5, 7, 9};   // media 5, suma de cuadrados 32, σ = 2
        assertEquals(5, Estadistica.media(v), E);
        assertEquals(2, Estadistica.desviacion(v), E);
        assertEquals(2, Estadistica.z(9, 5, 2), E);
        assertEquals(0, Estadistica.z(9, 5, 0), E);
    }

    @Test
    void cuantilesConInterpolacion() {
        double[] v = {1, 2, 3, 4};
        assertEquals(1.75, Estadistica.cuantil(v, 0.25), E);
        assertEquals(2.5, Estadistica.cuantil(v, 0.5), E);
        assertEquals(4, Estadistica.cuantil(v, 1), E);
    }

    @Test
    void clasesPorValorCuandoHayPocosDistintos() {
        assertEquals(List.of(new Estadistica.Clase(79, 79, 3), new Estadistica.Clase(80, 80, 1), new Estadistica.Clase(89, 89, 1)),
                Estadistica.clases(new long[] {0, 79, 79, 79, 80, 89}, 6));
    }

    @Test
    void clasesPorCuantilesConTodosDistintos() {
        long[] v = new long[12];
        for (int i = 0; i < 12; i++) v[i] = i + 1;
        List<Estadistica.Clase> c = Estadistica.clases(v, 6);
        assertEquals(6, c.size());
        assertEquals(12, c.stream().mapToInt(Estadistica.Clase::sectores).sum());
        assertEquals(new Estadistica.Clase(1, 2, 2), c.get(0));
    }

    @Test
    void clasesConEmpatesMasivosSeRepartenPorValoresDistintos() {
        long[] v = new long[100];
        Arrays.fill(v, 79);
        for (int i = 0; i < 8; i++) v[i] = 80 + i;
        List<Estadistica.Clase> c = Estadistica.clases(v, 6);
        assertEquals(true, c.size() >= 5);
        assertEquals(100, c.stream().mapToInt(Estadistica.Clase::sectores).sum());
    }

    @Test
    void laTendenciaEnPalabrasExigeSignificanciaYTamano() {
        // y = 2,4,5,4,5: b = 0,6; error de b = √0,8 / √10 = 0,2828; t = 2,12 < 3,182 (3 gl) → no es significativa
        assertEquals("Estable", Estadistica.sentido(Estadistica.regresion(new double[] {2, 4, 5, 4, 5}), 4));
        assertEquals("Al alza", Estadistica.sentido(Estadistica.regresion(new double[] {10, 12, 14, 16, 18}), 14));
        assertEquals("A la baja", Estadistica.sentido(Estadistica.regresion(new double[] {18, 16, 14, 12, 10}), 14));
        // recta exacta pero mínima: 1 unidad de cambio sobre 1000 no es apreciable
        assertEquals("Estable", Estadistica.sentido(Estadistica.regresion(new double[] {1000, 1000.25, 1000.5, 1000.75, 1001}), 1000.5));
        assertNull(Estadistica.sentido(null, 5));
        assertEquals(3.182, Estadistica.tCritico(3), E);
    }

    @Test
    void elPeriodoAnteriorTieneElMismoLargo() {
        Periodo.Rango r = Periodo.D90.rango(LocalDate.of(2026, 12, 7), LocalDate.of(2023, 10, 31));
        assertEquals(LocalDate.of(2026, 9, 9), r.desde());
        assertEquals(LocalDate.of(2026, 9, 8), r.antesHasta());
        assertEquals(90, java.time.temporal.ChronoUnit.DAYS.between(r.antesDesde(), r.antesHasta()) + 1);
        assertEquals(false, Periodo.TODO.rango(LocalDate.of(2026, 12, 7), LocalDate.of(2023, 10, 31)).hayAnterior());
        assertEquals(Periodo.ANIO, Periodo.de("cualquiera"));
    }

    @Test
    void elPorcentajeNoSeInventaSinPeriodoAnterior() {
        assertNull(new Analisis.Variacion(5, 0L).porcentaje());
        assertNull(new Analisis.Variacion(5, null).porcentaje());
        assertEquals(-50, new Analisis.Variacion(5, 10L).porcentaje());
    }

    @Test
    void laTendenciaNoUsaTramosSinDatos() {
        LocalDate lunes = LocalDate.of(2026, 9, 7);
        Periodo.Rango r = new Periodo.Rango(lunes, LocalDate.of(2026, 12, 7), null, null);
        LocalDate fin = LocalDate.of(2026, 10, 30);
        List<Analisis.Tramo> tramos = new java.util.ArrayList<>();
        for (int s = 0; s < 14; s++) {
            LocalDate i = lunes.plusWeeks(s);
            long total = s < 7 ? 100 + 10 * s : s == 7 ? 40 : 0;
            tramos.add(new Analisis.Tramo(i, i.plusDays(6), "s" + s, total, new long[] {total},
                    Analisis.completo(i, i.plusDays(6), r, fin)));
        }
        Analisis.Tendencia t = Analisis.calcular(tramos, false, r, fin);
        assertEquals(0, t.desdeRecta());
        assertEquals(6, t.hastaRecta());          // la semana del corte y las vacías quedan fuera
        assertEquals(10, t.recta().pendiente(), E);
        assertEquals(4, t.proyeccion().size());
        assertEquals(170, t.proyeccion().get(0).valor(), E);
        assertEquals("Las denuncias van en aumento", t.titulo());
        assertEquals("Al alza", t.sentido());
        assertEquals(130, t.promedio(), E);
        assertEquals("30/10/2026", t.datosHasta());
    }

    @Test
    void elRankingYLaDistribucion() {
        List<Analisis.Sector> s = Analisis.ordenar(Map.of(1L, 5L, 2L, 9L), Map.of(1L, 7L), Map.of(1L, "A", 2L, "B"));
        assertEquals("B", s.get(0).nombre());
        assertEquals(-2, s.get(1).v().diferencia());
        Analisis.Distribucion d = Analisis.distribucion(s);
        assertEquals(7, d.media(), E);
        assertEquals(2, d.desviacion(), E);
        assertEquals(2, d.barras().stream().mapToInt(Analisis.Barra::sectores).sum());
    }
}
