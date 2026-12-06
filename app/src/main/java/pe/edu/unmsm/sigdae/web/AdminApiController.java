package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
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
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/** Lista de posibles supervisores de una comisaria, para el formulario de oficiales (solo lectura, solo administrador). */
@RestController
@RequestMapping("/admin/api")
public class AdminApiController {

    private static final Logger log = LoggerFactory.getLogger(AdminApiController.class);

    private final AdminRepository repo;
    private final pe.edu.unmsm.sigdae.inbox.Etiquetas etiquetas;

    public AdminApiController(AdminRepository repo, pe.edu.unmsm.sigdae.inbox.Etiquetas etiquetas) {
        this.repo = repo;
        this.etiquetas = etiquetas;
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
