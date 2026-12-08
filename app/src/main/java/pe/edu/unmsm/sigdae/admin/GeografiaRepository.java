package pe.edu.unmsm.sigdae.admin;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/**
 * Lecturas de pkg_ui_geography (script 48) con el usuario Oracle del administrador. Si el script todavia no se
 * ejecuto, las dos devuelven {@code Optional.empty()} y la pantalla lo dice. Solo contornos y conteos.
 */
@Repository
public class GeografiaRepository {

    private static final long VIGENCIA_MS = 5 * 60_000L;
    /** ORA-06550: el paquete no existe o el rol no puede ejecutarlo. */
    private static final int NO_INSTALADO = 6550;

    public record Punto(long id, String nombre, long divisionId, String division, Double lat, Double lon,
                        long sectores, long oficiales, long denuncias) { }

    public record Contorno(long id, String nombre, long denuncias, String geojson) { }

    private final PoolsPorRol pools;
    private final AdminRepository admin;
    private List<Punto> puntos;
    private long cuando;
    private long version = -1;

    public GeografiaRepository(PoolsPorRol pools, AdminRepository admin) {
        this.pools = pools;
        this.admin = admin;
    }

    public synchronized Optional<List<Punto>> puntos() throws SQLException {
        long ahora = System.currentTimeMillis();
        if (puntos != null && version == admin.version() && ahora - cuando <= VIGENCIA_MS) {
            return Optional.of(puntos);
        }
        long v = admin.version();
        try (Connection cn = pools.de(Rol.ADMIN).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_geography.list_station_points }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.execute();
            List<Punto> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Punto(rs.getLong("STATION_ID"), rs.getString("STATION_NAME"), rs.getLong("DIVISION_ID"),
                            rs.getString("DIVISION_NAME"), numero(rs, "LATITUDE"), numero(rs, "LONGITUDE"),
                            rs.getLong("SECTORS"), rs.getLong("OFFICERS"), rs.getLong("COMPLAINTS")));
                }
            }
            puntos = List.copyOf(r);
            version = v;
            cuando = ahora;
            return Optional.of(puntos);
        } catch (SQLException e) {
            if (e.getErrorCode() == NO_INSTALADO) {
                return Optional.empty();
            }
            throw e;
        }
    }

    public Optional<List<Contorno>> contornos(long comisaria) throws SQLException {
        try (Connection cn = pools.de(Rol.ADMIN).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_geography.list_station_sectors(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, comisaria);
            cs.execute();
            List<Contorno> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Contorno(rs.getLong("SECTOR_ID"), rs.getString("SECTOR_NAME"), rs.getLong("COMPLAINTS"),
                            rs.getString("GEOJSON")));
                }
            }
            return Optional.of(r);
        } catch (SQLException e) {
            if (e.getErrorCode() == NO_INSTALADO) {
                return Optional.empty();
            }
            throw e;
        }
    }

    private static Double numero(ResultSet rs, String columna) throws SQLException {
        double v = rs.getDouble(columna);
        return rs.wasNull() ? null : v;
    }
}
