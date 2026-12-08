package pe.edu.unmsm.sigdae.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.mapa.Area;
import pe.edu.unmsm.sigdae.mapa.FiltroMapa;
import pe.edu.unmsm.sigdae.mapa.MapaRepository;
import pe.edu.unmsm.sigdae.mapa.Resultados.Celda;
import pe.edu.unmsm.sigdae.mapa.Resultados.Conteo;
import pe.edu.unmsm.sigdae.mapa.Resultados.DenunciaMapa;
import pe.edu.unmsm.sigdae.mapa.Resultados.DetalleCelda;
import pe.edu.unmsm.sigdae.mapa.Resultados.Poligono;
import pe.edu.unmsm.sigdae.mapa.Resultados.Resumen;

/**
 * API JSON del mapa del analista (solo lectura). Esta bajo /analista/api, asi que el interceptor ya responde 403 a
 * cualquier rol distinto del analista. Nunca devuelve denunciante, descripcion ni direccion; cada respuesta lleva
 * agregados o, como maximo, 50 denuncias del area pedida.
 */
@RestController
@RequestMapping("/analista/api")
public class MapaApiController {

    private static final Logger log = LoggerFactory.getLogger(MapaApiController.class);
    static final String MSG_BD = "No se pudo consultar el mapa en este momento. Intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int LIMITE_DENUNCIAS = 50;

    /** Error de parametros: 400 con un mensaje en español. */
    private static final class Peticion extends Exception {
        Peticion(String mensaje) {
            super(mensaje);
        }
    }

    @FunctionalInterface
    private interface Cuerpo {
        Object generar() throws SQLException, Peticion;
    }

    private final MapaRepository repo;
    private final Etiquetas etiquetas;
    private final ObjectMapper json;
    private final Analisis analisis;

    public MapaApiController(MapaRepository repo, Etiquetas etiquetas, ObjectMapper json, Analisis analisis) {
        this.analisis = analisis;
        this.repo = repo;
        this.etiquetas = etiquetas;
        this.json = json;
    }

    // ---- polígonos y listas ---------------------------------------------------------------------------------------
    /** Los sectores como FeatureCollection GeoJSON; casi no cambian, el navegador los puede guardar un rato. */
    @GetMapping("/sectores")
    public ResponseEntity<?> sectores() {
        return responder(() -> {
            ObjectNode fc = json.createObjectNode();
            fc.put("type", "FeatureCollection");
            ArrayNode features = fc.putArray("features");
            for (Poligono p : repo.poligonos()) {
                ObjectNode f = features.addObject();
                f.put("type", "Feature");
                ObjectNode props = f.putObject("properties");
                props.put("id", p.id());
                props.put("nombre", p.nombre());
                props.put("comisaria", p.comisariaId());
                try {
                    f.set("geometry", json.readTree(p.geojson()));
                } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                    throw new SQLException("GeoJSON invalido del sector " + p.id(), e);
                }
            }
            return fc;
        }, CacheControl.maxAge(java.time.Duration.ofMinutes(30)).cachePrivate());
    }

    @GetMapping("/filtros")
    public ResponseEntity<?> filtros() {
        return responder(() -> {
            ObjectNode r = json.createObjectNode();
            ArrayNode mods = r.putArray("modalidades");
            for (Conteo c : repo.modalidades()) {
                mods.addObject().put("id", c.id()).put("codigo", c.codigo()).put("texto", etiquetas.modalidad(c.codigo()).texto());
            }
            ArrayNode ests = r.putArray("estados");
            for (Conteo c : repo.estados()) {
                ests.addObject().put("codigo", c.codigo()).put("texto", etiquetas.estado(c.codigo()).texto());
            }
            return r;
        }, null);
    }

    // ---- resumen y conteos -----------------------------------------------------------------------------------------
    @GetMapping("/resumen")
    public ResponseEntity<?> resumen(@RequestParam(required = false) String modalidad,
                                     @RequestParam(required = false) String estado,
                                     @RequestParam(required = false) String desde,
                                     @RequestParam(required = false) String hasta,
                                     @RequestParam(required = false) String sector) {
        return responder(() -> {
            FiltroMapa f = filtro(modalidad, estado, desde, hasta, sector);
            Object[] t = repo.totales(f);
            Map<Long, Long> porSector = repo.conteosPorSector(f);
            long min = porSector.values().stream().mapToLong(Long::longValue).min().orElse(0);
            long max = porSector.values().stream().mapToLong(Long::longValue).max().orElse(0);
            List<Conteo> mods = new ArrayList<>();
            for (Conteo c : repo.porModalidad(f)) {
                mods.add(new Conteo(c.id(), c.codigo(), etiquetas.modalidad(c.codigo()).texto(), c.total()));
            }
            List<Conteo> ests = new ArrayList<>();
            for (Conteo c : repo.porEstado(f)) {
                ests.add(new Conteo(c.id(), c.codigo(), etiquetas.estado(c.codigo()).texto(), c.total()));
            }
            return new Resumen((Long) t[0], fecha((LocalDateTime) t[1]), fecha((LocalDateTime) t[2]), porSector, min, max,
                    mods, ests, Estadistica.clases(porSector.values().stream().mapToLong(Long::longValue).toArray(), 6));
        }, null);
    }

    /** Serie mensual de un sector (ficha del mapa), con los mismos filtros. */
    @GetMapping("/serie")
    public ResponseEntity<?> serie(@RequestParam String sector,
                                   @RequestParam(required = false) String modalidad,
                                   @RequestParam(required = false) String estado,
                                   @RequestParam(required = false) String desde,
                                   @RequestParam(required = false) String hasta) {
        return responder(() -> {
            FiltroMapa f = filtro(modalidad, estado, desde, hasta, sector);
            if (f.sectorId() == null) {
                throw new Peticion("Falta el sector.");
            }
            return Map.of("puntos", analisis.serieSector(f.sectorId(), f.desde(), f.hasta(), f.modalidadId(), f.estado()).stream()
                    .map(t -> Map.of("mes", t.etiqueta(), "total", t.total(), "completo", t.completo())).toList());
        }, null);
    }

    // ---- celdas y detalle ---------------------------------------------------------------------------------------------
    @GetMapping("/celdas")
    public ResponseEntity<?> celdas(@RequestParam String minLat, @RequestParam String minLon,
                                    @RequestParam String maxLat, @RequestParam String maxLon,
                                    @RequestParam(defaultValue = "14") String columnas,
                                    @RequestParam(required = false) String modalidad,
                                    @RequestParam(required = false) String estado,
                                    @RequestParam(required = false) String desde,
                                    @RequestParam(required = false) String hasta,
                                    @RequestParam(required = false) String sector) {
        return responder(() -> {
            Area a = area(minLat, minLon, maxLat, maxLon);
            int cols = entero(columnas, "columnas", 4, 60);
            List<Celda> celdas = repo.celdas(a, cols, filtro(modalidad, estado, desde, hasta, sector));
            return Map.of("celdas", celdas, "total", celdas.stream().mapToLong(Celda::total).sum());
        }, null);
    }

    @GetMapping("/celda")
    public ResponseEntity<?> celda(@RequestParam String minLat, @RequestParam String minLon,
                                   @RequestParam String maxLat, @RequestParam String maxLon,
                                   @RequestParam(required = false) String modalidad,
                                   @RequestParam(required = false) String estado,
                                   @RequestParam(required = false) String desde,
                                   @RequestParam(required = false) String hasta,
                                   @RequestParam(required = false) String sector) {
        return responder(() -> {
            Area a = area(minLat, minLon, maxLat, maxLon);
            FiltroMapa f = filtro(modalidad, estado, desde, hasta, sector);
            List<Conteo> porMod = new ArrayList<>();
            long total = 0;
            for (Conteo c : repo.areaPorModalidad(a, f)) {
                porMod.add(new Conteo(c.id(), c.codigo(), etiquetas.modalidad(c.codigo()).texto(), c.total()));
                total += c.total();
            }
            List<DenunciaMapa> lista = new ArrayList<>();
            for (Object[] fila : repo.areaDenuncias(a, f, LIMITE_DENUNCIAS)) {
                LocalDateTime fecha = (LocalDateTime) fila[1];
                Etiquetas.Estado es = etiquetas.estado((String) fila[2]);
                lista.add(new DenunciaMapa((Long) fila[0], fecha.getYear(), fecha.format(FECHA), (String) fila[2],
                        es.texto(), es.color(), (String) fila[3], etiquetas.modalidad((String) fila[3]).texto(), (String) fila[4]));
            }
            return new DetalleCelda(total, porMod, lista);
        }, null);
    }

    // ---- utilidades -----------------------------------------------------------------------------------------------------
    private ResponseEntity<?> responder(Cuerpo cuerpo, CacheControl cache) {
        try {
            ResponseEntity.BodyBuilder ok = ResponseEntity.ok();
            ok.cacheControl(cache != null ? cache : CacheControl.noStore());
            return ok.body(cuerpo.generar());
        } catch (Peticion e) {
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("error", e.getMessage()));
        } catch (SQLException e) {
            int ora = e.getErrorCode();
            log.warn("Fallo al consultar el mapa (ORA-{})", String.format("%05d", ora));
            if (ora == 20051 || ora == 20052) {
                return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                        .body(Map.of("error", "El área del mapa no es válida."));
            }
            return ResponseEntity.status(500).cacheControl(CacheControl.noStore()).body(Map.of("error", MSG_BD));
        }
    }

    private FiltroMapa filtro(String modalidad, String estado, String desde, String hasta, String sector) throws Peticion {
        Long mod = largo(modalidad, "modalidad");
        Long sec = largo(sector, "sector");
        String est = vacio(estado) ? null : estado.trim();
        if (est != null && (!etiquetas.esEstadoValido(est) || "OBSERVED".equals(est))) {
            throw new Peticion("El estado indicado no es válido.");
        }
        LocalDate d = fechaDia(desde, "inicial");
        LocalDate h = fechaDia(hasta, "final");
        if (d != null && h != null && d.isAfter(h)) {
            throw new Peticion("La fecha inicial no puede ser posterior a la final.");
        }
        return new FiltroMapa(mod, est, d, h, sec);
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    private static Long largo(String s, String que) throws Peticion {
        if (vacio(s)) {
            return null;
        }
        try {
            long v = Long.parseLong(s.trim());
            if (v <= 0) {
                throw new Peticion("El valor de " + que + " no es válido.");
            }
            return v;
        } catch (NumberFormatException e) {
            throw new Peticion("El valor de " + que + " no es válido.");
        }
    }

    private static LocalDate fechaDia(String s, String cual) throws Peticion {
        if (vacio(s)) {
            return null;
        }
        try {
            LocalDate d = LocalDate.parse(s.trim());
            if (d.getYear() < 2000 || d.getYear() > 2100) {
                throw new Peticion("La fecha " + cual + " está fuera del rango permitido.");
            }
            return d;
        } catch (DateTimeParseException e) {
            throw new Peticion("La fecha " + cual + " no es válida (use el formato año-mes-día).");
        }
    }

    private static Area area(String minLat, String minLon, String maxLat, String maxLon) throws Peticion {
        try {
            Area a = new Area(Double.parseDouble(minLat), Double.parseDouble(minLon), Double.parseDouble(maxLat),
                    Double.parseDouble(maxLon));
            if (a.minLat() >= a.maxLat() || a.minLon() >= a.maxLon() || a.minLat() < -90 || a.maxLat() > 90
                    || a.minLon() < -180 || a.maxLon() > 180) {
                throw new Peticion("El área del mapa no es válida.");
            }
            return a;
        } catch (NumberFormatException e) {
            throw new Peticion("El área del mapa no es válida.");
        }
    }

    private static int entero(String s, String que, int min, int max) throws Peticion {
        try {
            int v = Integer.parseInt(s.trim());
            if (v < min || v > max) {
                throw new Peticion("El valor de " + que + " debe estar entre " + min + " y " + max + ".");
            }
            return v;
        } catch (NumberFormatException e) {
            throw new Peticion("El valor de " + que + " no es válido.");
        }
    }

    private static String fecha(LocalDateTime t) {
        return t == null ? null : t.format(FECHA);
    }
}
