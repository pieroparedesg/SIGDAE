package pe.edu.unmsm.sigdae.inbox;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/** Lectura de las intervenciones de los casos del detective (pkg_ui_intervention, script 45). Solo lectura. */
@Repository
public class IntervencionRepository {

    private static final Logger log = LoggerFactory.getLogger(IntervencionRepository.class);
    /** ORA-06550: el paquete no existe o el rol no puede ejecutarlo (todavía no se corrió el script 45). */
    private static final int SIN_PAQUETE = 6550;

    private final PoolsPorRol pools;

    public IntervencionRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    /** Vacío = no disponible: la interfaz no muestra nada sobre intervenciones. */
    public Optional<List<Intervencion>> mias(Rol rol, long oficialId) {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_intervention.list_my_interventions(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            List<Intervencion> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Intervencion(rs.getLong("INTERVENTION_ID"), rs.getLong("COMPLAINT_ID"),
                            rs.getString("INTERVENTION_TYPE"), rs.getObject("SCHEDULED_AT_LIMA", LocalDateTime.class),
                            rs.getString("SECTOR_NAME"), rs.getString("OUTCOME"), rs.getString("STATE"),
                            rs.getInt("STAFF_TOTAL")));
                }
            }
            return Optional.of(r);
        } catch (SQLException e) {
            if (e.getErrorCode() != SIN_PAQUETE) {
                log.warn("No se pudieron leer las intervenciones (ORA-{})", String.format("%05d", e.getErrorCode()));
            }
            return Optional.empty();
        }
    }
}
