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
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/** Consultas de una denuncia (detalle, cronologia, alcance) y de los detectives, via pkg_complaint_query. */
@Repository
public class DetalleRepository {

    /** Donde esta una denuncia respecto a la comisaria del oficial. */
    public enum Alcance { PROPIA, OTRA_COMISARIA, NO_EXISTE }

    private final PoolsPorRol pools;

    public DetalleRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    public Alcance alcance(Rol rol, long oficialId, long denunciaId) throws SQLException {
        return leerAlcance(rol, oficialId, denunciaId, "{ ? = call sigdae.pkg_complaint_query.complaint_scope(?, ?) }");
    }

    /** Alcance de un caso del detective: PROPIA solo si es su detective principal. */
    public Alcance alcanceCaso(Rol rol, long oficialId, long denunciaId) throws SQLException {
        return leerAlcance(rol, oficialId, denunciaId, "{ ? = call sigdae.pkg_case_followup.case_scope(?, ?) }");
    }

    private Alcance leerAlcance(Rol rol, long oficialId, long id, String llamada) throws SQLException {
        long denunciaId = id;
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall(llamada)) {
            cs.registerOutParameter(1, Types.VARCHAR);
            cs.setLong(2, oficialId);
            cs.setLong(3, denunciaId);
            cs.execute();
            return switch (cs.getString(1)) {
                case "OWN" -> Alcance.PROPIA;
                case "OTHER" -> Alcance.OTRA_COMISARIA;
                default -> Alcance.NO_EXISTE;
            };
        }
    }

    public Optional<Detalle> detalle(Rol rol, long oficialId, long denunciaId) throws SQLException {
        return leerDetalle(rol, oficialId, denunciaId, "{ ? = call sigdae.pkg_complaint_query.get_detail(?, ?) }");
    }

    /** Detalle de un caso del detective (solo si es su detective principal). */
    public Optional<Detalle> detalleCaso(Rol rol, long oficialId, long denunciaId) throws SQLException {
        return leerDetalle(rol, oficialId, denunciaId, "{ ? = call sigdae.pkg_case_followup.get_case_detail(?, ?) }");
    }

    private Optional<Detalle> leerDetalle(Rol rol, long oficialId, long denunciaId, String llamada) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall(llamada)) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setLong(3, denunciaId);
            cs.execute();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                long principal = rs.getLong("PRINCIPAL_ID");
                Long principalId = rs.wasNull() ? null : principal;
                return Optional.of(new Detalle(rs.getLong("COMPLAINT_ID"),
                        Horas.aLima(rs.getObject("REGISTERED_AT", LocalDateTime.class)),
                        Horas.aLima(rs.getObject("OCCURRED_AT", LocalDateTime.class)),
                        rs.getString("STATUS"), "Y".equals(rs.getString("OBSERVED")), rs.getString("MODALITY"),
                        rs.getString("SECTOR_NAME"), rs.getString("COMPLAINANT_NAME"),
                        rs.getBigDecimal("DEMANDED_AMOUNT"), rs.getString("CURRENCY_CODE"),
                        rs.getString("PAYMENT_FREQUENCY"), TextoReparador.reparar(rs.getString("INCIDENT_ADDRESS")),
                        TextoReparador.reparar(rs.getString("DESCRIPTION")), rs.getString("REGISTERED_BY"), principalId,
                        rs.getString("PRINCIPAL_NAME")));
            }
        }
    }

    public List<Evento> cronologia(Rol rol, long oficialId, long denunciaId) throws SQLException {
        return leerCronologia(rol, oficialId, denunciaId, "{ ? = call sigdae.pkg_complaint_query.get_timeline(?, ?) }");
    }

    public List<Evento> cronologiaCaso(Rol rol, long oficialId, long denunciaId) throws SQLException {
        return leerCronologia(rol, oficialId, denunciaId, "{ ? = call sigdae.pkg_case_followup.get_case_timeline(?, ?) }");
    }

    private List<Evento> leerCronologia(Rol rol, long oficialId, long denunciaId, String llamada) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall(llamada)) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setLong(3, denunciaId);
            cs.execute();
            List<Evento> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Evento(rs.getString("STATUS"), rs.getString("OFFICER_NAME"),
                            Horas.aLima(rs.getObject("CHANGED_AT", LocalDateTime.class)), TextoReparador.reparar(rs.getString("REMARKS"))));
                }
            }
            return r;
        }
    }

    public List<DetectiveCarga> detectives(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_complaint_query.list_detectives(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            List<DetectiveCarga> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new DetectiveCarga(rs.getLong("ID"), rs.getString("CIP"),
                            rs.getString("FIRST_NAME") + " " + rs.getString("LAST_NAME"), rs.getString("RANK_NAME"),
                            rs.getInt("ACTIVE_CASES"), rs.getInt("CASE_LIMIT")));
                }
            }
            return r;
        }
    }
}
