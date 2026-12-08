package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.admin.GeografiaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/** Datos del administrador para la pagina: supervisores, mapa y ficha de comisaria (solo lectura, solo administrador). */
@RestController
@RequestMapping("/admin/api")
public class AdminApiController {

    private static final Logger log = LoggerFactory.getLogger(AdminApiController.class);

    private final AdminRepository repo;
    private final pe.edu.unmsm.sigdae.inbox.Etiquetas etiquetas;

    private final GeografiaRepository geografia;
    private final PanelAdmin panel;
    private final Nomina nomina;
    private final ObjectMapper json;

    public AdminApiController(AdminRepository repo, pe.edu.unmsm.sigdae.inbox.Etiquetas etiquetas,
                              GeografiaRepository geografia, PanelAdmin panel, Nomina nomina, ObjectMapper json) {
        this.geografia = geografia;
        this.panel = panel;
        this.nomina = nomina;
        this.json = json;
        this.repo = repo;
        this.etiquetas = etiquetas;
    }

    /** Un punto por comisaria; {@code disponible} es falso mientras no se ejecute el script 48. */
    @GetMapping("/mapa")
    public ResponseEntity<?> mapa() {
        try {
            var puntos = geografia.puntos();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("disponible", puntos.isPresent());
            r.put("comisarias", puntos.orElse(List.of()));
            return ok(r);
        } catch (SQLException e) {
            return fallo("el mapa", e);
        }
    }

    /** Contornos de los sectores de una comisaria. */
    @GetMapping("/mapa/{id}")
    public ResponseEntity<?> contornos(@PathVariable long id) {
        try {
            var contornos = geografia.contornos(id);
            List<Map<String, Object>> filas = new ArrayList<>();
            for (var c : contornos.orElse(List.of())) {
                Map<String, Object> f = new LinkedHashMap<>();
                f.put("id", c.id());
                f.put("nombre", c.nombre());
                f.put("denuncias", c.denuncias());
                f.put("geometria", json.readTree(c.geojson()));
                filas.add(f);
            }
            return ok(Map.of("disponible", contornos.isPresent(), "sectores", filas));
        } catch (SQLException e) {
            return fallo("los contornos", e);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            log.warn("El contorno de un sector de la comisaría {} no es GeoJSON válido", id);
            return ResponseEntity.status(500).body(Map.of("error", "No se pudo leer el contorno de un sector."));
        }
    }

    /** Ficha de una comisaria con las lecturas que ya existian (no depende del script 48). */
    @GetMapping("/comisaria/{id}")
    public ResponseEntity<?> ficha(@PathVariable long id) {
        try {
            PanelAdmin.Panel p = panel.datos();
            Comisaria c = p.comisarias().stream().filter(x -> x.id() == id).findFirst().orElse(null);
            if (c == null) {
                return ResponseEntity.status(404).body(Map.of("error", "La comisaría indicada ya no existe."));
            }
            List<Oficial> suyos = nomina.datos().oficiales().stream().filter(o -> o.comisariaId() == id).toList();
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", c.id());
            r.put("nombre", c.nombre());
            r.put("division", c.division());
            r.put("direccion", c.direccion());
            r.put("telefono", c.telefono());
            r.put("oficiales", suyos.size());
            r.put("activos", suyos.stream().filter(o -> "ACTIVE".equals(o.estado())).count());
            r.put("sectores", p.listaSectores().stream().filter(s -> s.comisariaId() == id)
                    .map(s -> Map.of("id", s.id(), "nombre", s.nombre(), "denuncias", s.denuncias())).toList());
            r.put("rangos", suyos.stream().sorted(Comparator.comparingInt(o -> etiquetas.ordenRango(o.rango())))
                    .collect(java.util.stream.Collectors.groupingBy(o -> etiquetas.rango(o.rango()), LinkedHashMap::new,
                            java.util.stream.Collectors.counting()))
                    .entrySet().stream().map(e -> Map.of("nombre", e.getKey(), "total", e.getValue())).toList());
            r.put("comandantes", suyos.stream().filter(o -> "COMMANDER".equals(o.rango()) && "ACTIVE".equals(o.estado()))
                    .map(o -> Map.of("id", o.id(), "nombre", o.nombreCompleto(), "cip", o.cip())).toList());
            return ok(r);
        } catch (SQLException e) {
            return fallo("la ficha de la comisaría", e);
        }
    }

    private static ResponseEntity<?> ok(Object cuerpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cuerpo);
    }

    private static ResponseEntity<?> fallo(String que, SQLException e) {
        log.warn("No se pudo leer {} (ORA-{})", que, String.format("%05d", e.getErrorCode()));
        return ResponseEntity.status(500).body(Map.of("error", AdminCatalogosController.MSG_BD));
    }

    @GetMapping("/supervisores")
    public ResponseEntity<?> supervisores(@RequestParam String comisaria) {
        long id;
        try {
            id = Long.parseLong(comisaria.trim());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "La comisaría indicada no es válida."));
        }
        try {
            List<Opcion> r = repo.supervisores(id, etiquetas::rango);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(r);
        } catch (SQLException e) {
            log.warn("No se pudieron leer los supervisores (ORA-{})", String.format("%05d", e.getErrorCode()));
            return ResponseEntity.status(500).body(Map.of("error", AdminCatalogosController.MSG_BD));
        }
    }
}
