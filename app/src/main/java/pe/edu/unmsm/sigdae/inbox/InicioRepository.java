package pe.edu.unmsm.sigdae.inbox;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Date;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/** Conteos de solo lectura para las pantallas de inicio, con pkg_crime_map (ya concedido a mesa y comisario). */
@Repository
public class InicioRepository {

    private final PoolsPorRol pools;

    public InicioRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    /** Denuncias de un sector, de todas las fechas (pkg_crime_map.count_by_sector). */
    public long denunciasDelSector(Rol rol, long sectorId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_crime_map.count_by_sector(?, ?, ?) }")) {
            cs.registerOutParameter(1, Types.INTEGER);
            cs.setLong(2, sectorId);
            cs.setDate(3, Date.valueOf(LocalDate.of(2000, 1, 1)));
            cs.setDate(4, Date.valueOf(LocalDate.now(ZoneId.of("America/Lima")).plusDays(1)));
            cs.execute();
            return cs.getLong(1);
        }
    }
}
