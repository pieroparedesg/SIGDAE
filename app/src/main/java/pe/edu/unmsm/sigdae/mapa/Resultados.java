package pe.edu.unmsm.sigdae.mapa;

import java.util.List;
import java.util.Map;

/** Respuestas del mapa del analista (se serializan a JSON). Ninguna lleva denunciante, descripcion ni direccion. */
public final class Resultados {

    private Resultados() { }

    public record Poligono(long id, String nombre, long comisariaId, String geojson) { }

    public record Conteo(long id, String codigo, String texto, long total) { }

    public record Resumen(long total, String primera, String ultima, Map<Long, Long> sectores, long min, long max,
                          List<Conteo> porModalidad, List<Conteo> porEstado,
                          List<pe.edu.unmsm.sigdae.web.Estadistica.Clase> clases) { }

    public record Celda(double lat, double lon, long total, Long id, double[] limites) { }

    public record DenunciaMapa(long id, int anio, String fecha, String estadoCodigo, String estado, String color,
                               String modalidadCodigo, String modalidad, String sector) { }

    public record DetalleCelda(long total, List<Conteo> porModalidad, List<DenunciaMapa> denuncias) { }
}
