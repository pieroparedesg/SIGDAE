package pe.edu.unmsm.sigdae.inbox;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;

/**
 * Registro de denuncias nuevas con pkg_complaint_mgmt (denunciante) y pkg_complaint_workflow
 * (denuncia), mas las listas del formulario de pkg_complaint_query. Los procedimientos no hacen
 * COMMIT: la transaccion se controla aqui, completa o nada.
 */
@Repository
public class RegistroRepository {

    private static final Logger log = LoggerFactory.getLogger(RegistroRepository.class);

    private static final String BUSCAR_DENUNCIANTE = "{ ? = call sigdae.pkg_complaint_query.find_complainant(?) }";
    private static final String AGREGAR_DENUNCIANTE = "{ call sigdae.pkg_complaint_mgmt.add_complainant(?, ?, ?, ?, ?) }";
    private static final String REGISTRAR =
            "{ ? = call sigdae.pkg_ui_workflow.register_complaint_at(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) }";

    private final PoolsPorRol pools;

    public RegistroRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    public List<Opcion> modalidades(Rol rol) throws SQLException {
        return opciones(rol, "{ ? = call sigdae.pkg_complaint_query.list_modalities }", "NAME");
    }

    public List<Opcion> monedas(Rol rol) throws SQLException {
        return opciones(rol, "{ ? = call sigdae.pkg_complaint_query.list_currencies }", "CODE");
    }

    private List<Opcion> opciones(Rol rol, String llamada, String columnaTexto) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall(llamada)) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.execute();
            List<Opcion> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new Opcion(rs.getLong("ID"), rs.getString(columnaTexto)));
                }
            }
            return r;
        }
    }

    public List<SectorRef> sectores(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_complaint_query.list_sectors(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            List<SectorRef> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new SectorRef(rs.getLong("ID"), rs.getString("NAME"),
                            rs.getBigDecimal("LATITUDE"), rs.getBigDecimal("LONGITUDE")));
                }
            }
            return r;
        }
    }

    /** Registra la denuncia (y el denunciante si es nuevo) en una sola transaccion. Devuelve el id nuevo. */
    public Resultado registrar(Rol rol, long oficialId, NuevaDenuncia d) throws SQLException, RegistroException {
        try (Connection cn = pools.de(rol).getConnection()) {
            cn.setAutoCommit(false);
            try {
                Long denuncianteId = null;
                boolean reutilizado = false;
                if (d.dni() != null) {
                    denuncianteId = buscarDenunciante(cn, d.dni());
                    reutilizado = denuncianteId != null;
                    if (denuncianteId == null) {
                        denuncianteId = agregarDenunciante(cn, d);
                    }
                }
                long id = registrarDenuncia(cn, oficialId, denuncianteId, d);
                cn.commit();
                return new Resultado(id, reutilizado);
            } catch (SQLException e) {
                cn.rollback();
                int ora = codigoOracle(e);
                log.warn("No se pudo registrar la denuncia (ORA-{})", String.format("%05d", ora));
                String msg = mensajeNegocio(ora);
                if (msg != null) {
                    throw new RegistroException(msg);
                }
                throw e;
            }
        }
    }

    public record Resultado(long id, boolean denuncianteReutilizado) { }

    private Long buscarDenunciante(Connection cn, String dni) throws SQLException {
        try (CallableStatement cs = cn.prepareCall(BUSCAR_DENUNCIANTE)) {
            cs.registerOutParameter(1, Types.NUMERIC);
            cs.setString(2, dni);
            cs.execute();
            long v = cs.getLong(1);
            return cs.wasNull() ? null : v;
        }
    }

    private long agregarDenunciante(Connection cn, NuevaDenuncia d) throws SQLException {
        try (CallableStatement cs = cn.prepareCall(AGREGAR_DENUNCIANTE)) {
            cs.setString(1, d.nombres());
            cs.setString(2, d.apellidos());
            cs.setString(3, d.dni());
            cs.setString(4, d.telefono());
            cs.registerOutParameter(5, Types.NUMERIC);
            cs.execute();
            return cs.getLong(5);
        }
    }

    private long registrarDenuncia(Connection cn, long oficialId, Long denuncianteId, NuevaDenuncia d) throws SQLException {
        try (CallableStatement cs = cn.prepareCall(REGISTRAR)) {
            cs.registerOutParameter(1, Types.NUMERIC);
            cs.setLong(2, d.modalidadId());
            if (denuncianteId == null) {
                cs.setNull(3, Types.NUMERIC);
            } else {
                cs.setLong(3, denuncianteId);
            }
            cs.setLong(4, oficialId);
            cs.setTimestamp(5, Timestamp.valueOf(d.ocurrioUtc()));
            cs.setString(6, d.descripcion());
            cs.setString(7, d.direccion());
            cs.setString(8, d.identidadProtegida() ? "Y" : "N");
            // register_complaint_at (script 38): sector elegido, punto marcado (o el de referencia del sector) y medio.
            cs.setLong(9, d.sector().id());
            cs.setBigDecimal(10, d.latitud() != null ? d.latitud() : d.sector().latitud());
            cs.setBigDecimal(11, d.longitud() != null ? d.longitud() : d.sector().longitud());
            setNumero(cs, 12, d.monto());
            if (d.monedaId() == null) {
                cs.setNull(13, Types.NUMERIC);
            } else {
                cs.setLong(13, d.monedaId());
            }
            if (d.frecuencia() == null) {
                cs.setNull(14, Types.VARCHAR);
            } else {
                cs.setString(14, d.frecuencia());
            }
            if (d.canal() == null) {
                cs.setNull(15, Types.VARCHAR);
            } else {
                cs.setString(15, d.canal());
            }
            cs.execute();
            return cs.getLong(1);
        }
    }

    private static void setNumero(CallableStatement cs, int i, BigDecimal v) throws SQLException {
        if (v == null) {
            cs.setNull(i, Types.NUMERIC);
        } else {
            cs.setBigDecimal(i, v);
        }
    }

    private static int codigoOracle(Throwable t) {
        for (Throwable x = t; x != null; x = x.getCause()) {
            if (x instanceof SQLException s && s.getErrorCode() != 0) {
                return s.getErrorCode();
            }
        }
        return 0;
    }

    /** Errores conocidos de reglas de negocio y restricciones, en lenguaje claro. */
    private static String mensajeNegocio(int ora) {
        return switch (ora) {
            case 20022 -> "La ubicación elegida queda fuera de todos los sectores de la comisaría.";
            case 20083 -> "El punto marcado queda fuera del sector elegido. Márquelo dentro del sector o cambie el sector.";
            case 20084 -> "El sector elegido no pertenece a su comisaría.";
            case 20085 -> "El medio por el que llegó la exigencia no es válido.";
            case 1 -> "Ya existe un denunciante con ese DNI.";
            case 2290 -> "Algún dato no cumple las reglas de la denuncia (fechas, monto o moneda). Revise el formulario.";
            case 12899, 1401 -> "Algún texto es más largo de lo permitido (las tildes y la «ñ» ocupan el doble). Acórtelo y vuelva a registrar.";
            default -> null;
        };
    }
}
