package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/**
 * Acceso a pkg_complaint_query con JDBC puro. Cada llamada usa el pool del rol, es decir el
 * usuario Oracle de ese rol, de modo que la base aplica sus grants.
 */
@Repository
public class BandejaRepository {

    private static final String LISTAR = "{ ? = call sigdae.pkg_complaint_query.list_inbox(?, ?, ?, ?) }";
    private static final String CONTAR = "{ ? = call sigdae.pkg_complaint_query.count_by_status(?) }";

    private final PoolsPorRol pools;

    public BandejaRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    /** Una pagina de denuncias de la comisaria del oficial; {@code estado} nulo = todos. */
    public PaginaDenuncias pagina(Rol rol, long oficialId, String estado, int pagina, int tamano) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall(LISTAR)) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            if (estado == null) {
                cs.setNull(3, Types.VARCHAR);
            } else {
                cs.setString(3, estado);
            }
            cs.setInt(4, (pagina - 1) * tamano);
            cs.setInt(5, tamano);
            cs.execute();
            List<Denuncia> filas = new ArrayList<>();
            int total = 0;
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    total = rs.getInt("TOTAL_ROWS");
                    BigDecimal monto = rs.getBigDecimal("DEMANDED_AMOUNT");
                    filas.add(new Denuncia(rs.getLong("COMPLAINT_ID"),
                            Horas.aLima(rs.getObject("REGISTERED_AT", LocalDateTime.class)),
                            rs.getString("STATUS"), "Y".equals(rs.getString("OBSERVED")), rs.getString("MODALITY"), rs.getString("SECTOR_NAME"),
                            rs.getString("COMPLAINANT_NAME"), monto, rs.getString("CURRENCY_CODE"),
                            TextoReparador.reparar(rs.getString("INCIDENT_ADDRESS"))));
                }
            }
            return new PaginaDenuncias(filas, total, pagina, tamano);
        }
    }

    /** Total de denuncias por estado de la comisaria del oficial: todos los del catalogo, en su orden. */
    public Map<String, Integer> conteos(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall(CONTAR)) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            Map<String, Integer> r = new LinkedHashMap<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.put(rs.getString("STATUS"), rs.getInt("TOTAL"));
                }
            }
            return r;
        }
    }
}
