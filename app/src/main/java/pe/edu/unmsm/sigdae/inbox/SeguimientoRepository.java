package pe.edu.unmsm.sigdae.inbox;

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
import pe.edu.unmsm.sigdae.inbox.DetalleRepository.Alcance;

/** Lecturas de pkg_case_followup: casos del detective, solicitudes y listas del comisario. */
@Repository
public class SeguimientoRepository {

    private final PoolsPorRol pools;

    public SeguimientoRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    /** Casos donde el oficial es detective principal; {@code estado} nulo = todos, «ACTIVE» = no cerrados. */
    public PaginaCasos misCasos(Rol rol, long oficialId, String estado, int pagina, int tamano) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.list_my_cases(?, ?, ?, ?) }")) {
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
            List<Caso> filas = new ArrayList<>();
            int total = 0;
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    total = rs.getInt("TOTAL_ROWS");
                    filas.add(new Caso(rs.getLong("COMPLAINT_ID"),
                            Horas.aLima(rs.getObject("REGISTERED_AT", LocalDateTime.class)), rs.getString("STATUS"),
                            rs.getString("MODALITY"), rs.getString("SECTOR_NAME"), rs.getString("COMPLAINANT_NAME"),
                            rs.getBigDecimal("DEMANDED_AMOUNT"), rs.getString("CURRENCY_CODE"),
                            TextoReparador.reparar(rs.getString("INCIDENT_ADDRESS")), Horas.aLima(rs.getObject("ASSIGNED_AT", LocalDateTime.class)),
                            rs.getString("PENDING_REQUEST")));
                }
            }
            return new PaginaCasos(filas, total, pagina, tamano);
        }
    }

    /** «ACTIVE» primero y luego todos los estados del catalogo, con su total (0 incluido). */
    public Map<String, Integer> conteos(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.count_my_cases(?) }")) {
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

    public Carga carga(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.workload(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                rs.next();
                return new Carga(rs.getInt("ACTIVE_CASES"), rs.getInt("CASE_LIMIT"));
            }
        }
    }

    /** Todas las solicitudes de una denuncia de la comisaria del oficial, la mas reciente primero. */
    public List<Solicitud> solicitudes(Rol rol, long oficialId, long denunciaId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.list_case_requests(?, ?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setLong(3, denunciaId);
            cs.execute();
            List<Solicitud> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Solicitud(rs.getLong("ID"), rs.getString("REQUEST_TYPE"), TextoReparador.reparar(rs.getString("REASON")),
                            Horas.aLima(rs.getObject("REQUESTED_AT", LocalDateTime.class)),
                            rs.getString("REQUESTED_BY_NAME"), rs.getString("STATUS"), rs.getString("DECIDED_BY_NAME"),
                            Horas.aLima(rs.getObject("DECIDED_AT", LocalDateTime.class)), TextoReparador.reparar(rs.getString("DECISION_NOTES"))));
                }
            }
            return r;
        }
    }

    /** Solicitudes pendientes de la comisaria del comisario, la mas antigua primero. */
    public List<SolicitudPendiente> pendientes(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.list_pending_requests(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            List<SolicitudPendiente> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new SolicitudPendiente(rs.getLong("REQUEST_ID"), rs.getLong("COMPLAINT_ID"),
                            rs.getString("REQUEST_TYPE"), TextoReparador.reparar(rs.getString("REASON")),
                            Horas.aLima(rs.getObject("REQUESTED_AT", LocalDateTime.class)),
                            rs.getString("REQUESTED_BY_NAME"), rs.getString("CASE_STATUS"), rs.getString("MODALITY"),
                            rs.getString("SECTOR_NAME")));
                }
            }
            return r;
        }
    }

    public List<Opcion> fiscalias(Rol rol) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.list_prosecutor_offices }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.execute();
            List<Opcion> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Opcion(rs.getLong("ID"), Etiquetas.nombreFiscalia(rs.getString("NAME"))));
                }
            }
            return r;
        }
    }

    public Alcance alcanceSolicitud(Rol rol, long oficialId, long solicitudId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_case_followup.request_scope(?, ?) }")) {
            cs.registerOutParameter(1, Types.VARCHAR);
            cs.setLong(2, oficialId);
            cs.setLong(3, solicitudId);
            cs.execute();
            return switch (cs.getString(1)) {
                case "OWN" -> Alcance.PROPIA;
                case "OTHER" -> Alcance.OTRA_COMISARIA;
                default -> Alcance.NO_EXISTE;
            };
        }
    }
}
