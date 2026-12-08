package pe.edu.unmsm.sigdae.admin;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Division;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.admin.Datos.Pagina;
import pe.edu.unmsm.sigdae.admin.Datos.Sector;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/**
 * Lecturas de pkg_admin_query y escrituras de pkg_catalog_mgmt, pkg_personnel_mgmt y pkg_geography_mgmt con el
 * usuario Oracle del administrador de datos. Cada escritura es una transaccion (los procedimientos no hacen COMMIT).
 */
@Repository
public class AdminRepository {

    private static final Logger log = LoggerFactory.getLogger(AdminRepository.class);
    private static final Rol ROL = Rol.ADMIN;

    private final PoolsPorRol pools;

    public AdminRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    @FunctionalInterface
    private interface Parametros {
        void asignar(CallableStatement cs) throws SQLException;
    }

    @FunctionalInterface
    private interface Lector<T> {
        T leer(ResultSet rs) throws SQLException;
    }

    private <T> T consultar(String llamada, Parametros p, Lector<T> lector) throws SQLException {
        try (Connection cn = pools.de(ROL).getConnection();
             CallableStatement cs = cn.prepareCall(llamada)) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            p.asignar(cs);
            cs.execute();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                return lector.leer(rs);
            }
        }
    }

    private static void largo(CallableStatement cs, int i, Long v) throws SQLException {
        if (v == null) {
            cs.setNull(i, Types.NUMERIC);
        } else {
            cs.setLong(i, v);
        }
    }

    private static void texto(CallableStatement cs, int i, String v) throws SQLException {
        if (v == null || v.isBlank()) {
            cs.setNull(i, Types.VARCHAR);
        } else {
            cs.setString(i, v);
        }
    }

    // ---- catalogos ---------------------------------------------------------------------------------------------
    public List<Item> catalogo(Catalogo c) throws SQLException {
        String fn = switch (c) {
            case MODALIDADES -> "list_modalities";
            case MONEDAS -> "list_currencies";
            case FISCALIAS -> "list_prosecutor_offices";
            case ESPECIALIDADES -> "list_specialties";
            case RANGOS -> "list_ranks";
            case ESTADOS -> "list_statuses";
        };
        return consultar("{ ? = call sigdae.pkg_admin_query." + fn + " }", cs -> { }, rs -> {
            List<Item> r = new ArrayList<>();
            while (rs.next()) {
                r.add(c.conCodigo()
                        ? new Item(rs.getLong("ID"), rs.getString("CODE"), rs.getString("SYMBOL"), rs.getLong("IN_USE"))
                        : new Item(rs.getLong("ID"), rs.getString("NAME"), null, rs.getLong("IN_USE")));
            }
            return r;
        });
    }

    public void crearItem(Catalogo c, String nombre, String simbolo) throws SQLException, AdminException {
        String llamada = switch (c) {
            case MODALIDADES -> "{ call sigdae.pkg_catalog_mgmt.add_extortion_modality(?, ?) }";
            case MONEDAS -> "{ call sigdae.pkg_catalog_mgmt.add_currency(?, ?, ?) }";
            case FISCALIAS -> "{ call sigdae.pkg_catalog_mgmt.add_prosecutor_office(?, ?) }";
            case ESPECIALIDADES -> "{ call sigdae.pkg_personnel_mgmt.add_specialty(?, ?) }";
            case RANGOS -> "{ call sigdae.pkg_personnel_mgmt.add_police_rank(?, ?) }";
            case ESTADOS -> throw new AdminException("Los estados de denuncia no se pueden crear: los usan las reglas del sistema.");
        };
        escribir("crear", llamada, cs -> {
            cs.setString(1, nombre);
            if (c.conCodigo()) {
                cs.setString(2, simbolo);
                cs.registerOutParameter(3, Types.NUMERIC);
            } else {
                cs.registerOutParameter(2, Types.NUMERIC);
            }
        }, c.singular(), nombre);
    }

    public void editarItem(Catalogo c, long id, String nombre, String simbolo) throws SQLException, AdminException {
        String llamada = switch (c) {
            case MODALIDADES -> "{ call sigdae.pkg_catalog_mgmt.modify_extortion_modality(?, ?) }";
            case MONEDAS -> "{ call sigdae.pkg_catalog_mgmt.modify_currency(?, ?, ?) }";
            case FISCALIAS -> "{ call sigdae.pkg_catalog_mgmt.modify_prosecutor_office(?, ?) }";
            case ESPECIALIDADES -> "{ call sigdae.pkg_personnel_mgmt.modify_specialty(?, ?) }";
            case RANGOS -> "{ call sigdae.pkg_personnel_mgmt.modify_police_rank(?, ?) }";
            case ESTADOS -> throw new AdminException("Los estados de denuncia son de solo lectura: los usan las reglas del sistema.");
        };
        escribir("editar", llamada, cs -> {
            cs.setLong(1, id);
            cs.setString(2, nombre);
            if (c.conCodigo()) {
                cs.setString(3, simbolo);
            }
        }, c.singular(), nombre);
    }

    public void eliminarItem(Catalogo c, long id, String nombre) throws SQLException, AdminException {
        String llamada = switch (c) {
            case MODALIDADES -> "{ call sigdae.pkg_catalog_mgmt.remove_extortion_modality(?) }";
            case MONEDAS -> "{ call sigdae.pkg_catalog_mgmt.remove_currency(?) }";
            case FISCALIAS -> "{ call sigdae.pkg_catalog_mgmt.remove_prosecutor_office(?) }";
            case ESPECIALIDADES -> "{ call sigdae.pkg_personnel_mgmt.remove_specialty(?) }";
            case RANGOS -> "{ call sigdae.pkg_personnel_mgmt.remove_police_rank(?) }";
            case ESTADOS -> throw new AdminException("Los estados de denuncia no se pueden eliminar: los usan las reglas del sistema.");
        };
        escribir("eliminar", llamada, cs -> cs.setLong(1, id), c.singular(), nombre);
    }

    // ---- personal --------------------------------------------------------------------------------------------------
    public Pagina<Oficial> oficiales(Long comisaria, Long rango, Long especialidad, String estado, String buscar,
                                     int pagina, int tamano) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.list_officers(?, ?, ?, ?, ?, ?, ?) }", cs -> {
            largo(cs, 2, comisaria);
            largo(cs, 3, rango);
            largo(cs, 4, especialidad);
            texto(cs, 5, estado);
            texto(cs, 6, buscar);
            cs.setInt(7, (pagina - 1) * tamano);
            cs.setInt(8, tamano);
        }, rs -> {
            List<Oficial> filas = new ArrayList<>();
            int total = 0;
            while (rs.next()) {
                total = rs.getInt("TOTAL_ROWS");
                filas.add(oficial(rs));
            }
            return new Pagina<>(filas, total, pagina, tamano);
        });
    }

    public Optional<Oficial> oficial(long id) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.get_officer(?) }", cs -> cs.setLong(2, id),
                rs -> rs.next() ? Optional.of(oficial(rs)) : Optional.empty());
    }

    private static Oficial oficial(ResultSet rs) throws SQLException {
        long sup = rs.getLong("SUPERVISOR_ID");
        Long supervisorId = rs.wasNull() ? null : sup;
        return new Oficial(rs.getLong("ID"), rs.getString("CIP"), rs.getString("FIRST_NAME"), rs.getString("LAST_NAME"),
                rs.getLong("STATION_ID"), rs.getString("STATION_NAME"), rs.getLong("RANK_ID"), rs.getString("RANK_NAME"),
                rs.getLong("SPECIALTY_ID"), rs.getString("SPECIALTY_NAME"), supervisorId, rs.getString("SUPERVISOR_NAME"),
                rs.getString("STATUS"), rs.getLong("ACTIVE_CASES"));
    }

    /** Posibles supervisores de una comisaria; {@code rangoEs} traduce el rango para el texto de la opcion. */
    public List<Opcion> supervisores(long comisaria, java.util.function.UnaryOperator<String> rangoEs) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.list_supervisors(?) }", cs -> cs.setLong(2, comisaria), rs -> {
            List<Opcion> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Opcion(rs.getLong("ID"), rs.getString("NAME") + " · " + rangoEs.apply(rs.getString("RANK_NAME"))
                        + " · CIP " + rs.getString("CIP")));
            }
            return r;
        });
    }

    /** Comisarios activos de la comisaria, sin contar al oficial indicado. */
    public long comisariosActivos(long comisaria, Long excluir) throws SQLException {
        try (Connection cn = pools.de(ROL).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_admin_query.count_commanders(?, ?) }")) {
            cs.registerOutParameter(1, Types.NUMERIC);
            cs.setLong(2, comisaria);
            largo(cs, 3, excluir);
            cs.execute();
            return cs.getLong(1);
        }
    }

    public long crearOficial(Oficial o) throws SQLException, AdminException {
        long[] id = new long[1];
        escribir("crear", "{ call sigdae.pkg_personnel_mgmt.add_officer(?, ?, ?, ?, ?, ?, ?, ?, ?) }", cs -> {
            cs.setLong(1, o.comisariaId());
            cs.setLong(2, o.rangoId());
            cs.setLong(3, o.especialidadId());
            if (o.supervisorId() == null) {
                cs.setNull(4, Types.NUMERIC);
            } else {
                cs.setLong(4, o.supervisorId());
            }
            cs.setString(5, o.cip());
            cs.setString(6, o.nombres());
            cs.setString(7, o.apellidos());
            cs.setString(8, o.estado());
            cs.registerOutParameter(9, Types.NUMERIC);
        }, cs -> id[0] = cs.getLong(9), "oficial", o.cip());
        return id[0];
    }

    public void editarOficial(Oficial o) throws SQLException, AdminException {
        escribir("editar", "{ call sigdae.pkg_personnel_mgmt.modify_officer(?, ?, ?, ?, ?, ?, ?, ?, ?) }", cs -> {
            cs.setLong(1, o.id());
            cs.setLong(2, o.comisariaId());
            cs.setLong(3, o.rangoId());
            cs.setLong(4, o.especialidadId());
            if (o.supervisorId() == null) {
                cs.setNull(5, Types.NUMERIC);
            } else {
                cs.setLong(5, o.supervisorId());
            }
            cs.setString(6, o.cip());
            cs.setString(7, o.nombres());
            cs.setString(8, o.apellidos());
            cs.setString(9, o.estado());
        }, "oficial", o.cip());
    }

    // ---- geografia ----------------------------------------------------------------------------------------------------
    public List<Division> divisiones() throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.list_divisions }", cs -> { }, rs -> {
            List<Division> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Division(rs.getLong("ID"), rs.getString("NAME"), rs.getString("ZONE_NAME"), rs.getLong("STATIONS")));
            }
            return r;
        });
    }

    public List<Opcion> opcionesComisarias() throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.list_station_options }", cs -> { }, rs -> {
            List<Opcion> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Opcion(rs.getLong("ID"), rs.getString("NAME")));
            }
            return r;
        });
    }

    public Pagina<Comisaria> comisarias(Long division, String buscar, int pagina, int tamano) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.list_stations(?, ?, ?, ?) }", cs -> {
            largo(cs, 2, division);
            texto(cs, 3, buscar);
            cs.setInt(4, (pagina - 1) * tamano);
            cs.setInt(5, tamano);
        }, rs -> {
            List<Comisaria> filas = new ArrayList<>();
            int total = 0;
            while (rs.next()) {
                total = rs.getInt("TOTAL_ROWS");
                filas.add(comisaria(rs));
            }
            return new Pagina<>(filas, total, pagina, tamano);
        });
    }

    public Optional<Comisaria> comisaria(long id) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.get_station(?) }", cs -> cs.setLong(2, id),
                rs -> rs.next() ? Optional.of(comisaria(rs)) : Optional.empty());
    }

    private static Comisaria comisaria(ResultSet rs) throws SQLException {
        return new Comisaria(rs.getLong("ID"), rs.getLong("DIVISION_ID"), rs.getString("DIVISION_NAME"), rs.getString("NAME"),
                rs.getString("ADDRESS"), rs.getString("PHONE"), rs.getLong("SECTORS"), rs.getLong("OFFICERS"));
    }

    public void crearComisaria(long division, String nombre, String direccion, String telefono) throws SQLException, AdminException {
        escribir("crear", "{ call sigdae.pkg_geography_mgmt.add_police_station(?, ?, ?, ?, ?) }", cs -> {
            cs.setLong(1, division);
            cs.setString(2, nombre);
            cs.setString(3, direccion);
            cs.setString(4, telefono);
            cs.registerOutParameter(5, Types.NUMERIC);
        }, "comisaría", nombre);
    }

    public void editarComisaria(long id, long division, String nombre, String direccion, String telefono) throws SQLException, AdminException {
        escribir("editar", "{ call sigdae.pkg_geography_mgmt.modify_police_station(?, ?, ?, ?, ?) }", cs -> {
            cs.setLong(1, id);
            cs.setLong(2, division);
            cs.setString(3, nombre);
            cs.setString(4, direccion);
            cs.setString(5, telefono);
        }, "comisaría", nombre);
    }

    public Pagina<Sector> sectores(Long comisaria, String buscar, int pagina, int tamano) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.list_sectors(?, ?, ?, ?) }", cs -> {
            largo(cs, 2, comisaria);
            texto(cs, 3, buscar);
            cs.setInt(4, (pagina - 1) * tamano);
            cs.setInt(5, tamano);
        }, rs -> {
            List<Sector> filas = new ArrayList<>();
            int total = 0;
            while (rs.next()) {
                total = rs.getInt("TOTAL_ROWS");
                filas.add(sector(rs));
            }
            return new Pagina<>(filas, total, pagina, tamano);
        });
    }

    public Optional<Sector> sector(long id) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_admin_query.get_sector(?) }", cs -> cs.setLong(2, id),
                rs -> rs.next() ? Optional.of(sector(rs)) : Optional.empty());
    }

    private static Sector sector(ResultSet rs) throws SQLException {
        return new Sector(rs.getLong("ID"), rs.getLong("STATION_ID"), rs.getString("STATION_NAME"), rs.getString("NAME"),
                rs.getString("DESCRIPTION"), rs.getLong("COMPLAINTS"));
    }

    /** Edita nombre, descripcion y comisaria de un sector; el contorno no se toca. */
    public void editarSector(long id, long comisaria, String nombre, String descripcion) throws SQLException, AdminException {
        escribir("editar", "{ call sigdae.pkg_admin_query.update_sector_info(?, ?, ?, ?) }", cs -> {
            cs.setLong(1, id);
            cs.setLong(2, comisaria);
            cs.setString(3, nombre);
            texto(cs, 4, descripcion);
        }, "sector", nombre);
    }

    /** Cambia con cada escritura confirmada: sirve para descartar los resumenes guardados. */
    public long version() {
        return version.get();
    }

    private final java.util.concurrent.atomic.AtomicLong version = new java.util.concurrent.atomic.AtomicLong();

    // ---- escritura comun ------------------------------------------------------------------------------------------------
    private void escribir(String accion, String llamada, Parametros p, String objeto, String nombre) throws SQLException, AdminException {
        escribir(accion, llamada, p, cs -> { }, objeto, nombre);
    }

    private void escribir(String accion, String llamada, Parametros p, Parametros despues, String objeto, String nombre)
            throws SQLException, AdminException {
        try (Connection cn = pools.de(ROL).getConnection()) {
            cn.setAutoCommit(false);
            try (CallableStatement cs = cn.prepareCall(llamada)) {
                p.asignar(cs);
                cs.execute();
                despues.asignar(cs);
                cn.commit();
                version.incrementAndGet();
            } catch (SQLException e) {
                cn.rollback();
                int ora = codigoOracle(e);
                log.warn("Administracion de datos: {} de {} rechazado o fallido (ORA-{})", accion, objeto, String.format("%05d", ora));
                String msg = mensaje(ora, accion, objeto, nombre);
                if (msg != null) {
                    throw new AdminException(msg);
                }
                throw e;
            }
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

    /** Errores de los paquetes y de las restricciones de la base (llaves foraneas sin cascada) en español claro. */
    static String mensaje(int ora, String accion, String objeto, String nombre) {
        return switch (ora) {
            case 20002, 2292 -> "No se puede eliminar «" + nombre + "»: está en uso (otros registros lo referencian). "
                    + "Elimínelo solo cuando ya nada lo use.";
            case 20001 -> "El " + objeto + " indicado ya no existe. Actualice la lista.";
            case 1 -> "Ya existe un registro con ese valor (" + nombre + "). Los nombres y códigos no se pueden repetir.";
            case 2291 -> "Algún dato elegido no existe en el sistema (comisaría, rango, especialidad o supervisor). Actualice la página.";
            case 2290 -> "Algún dato no cumple las reglas de la base. Revise el formulario.";
            case 12899, 1401 -> "Algún texto es más largo de lo permitido (las tildes y la «ñ» ocupan el doble). Revise el formulario.";
            case 1400 -> "Falta un dato obligatorio.";
            case 20071, 20072, 20073 -> "«" + nombre + "» lo usan las reglas del sistema: la base no permite renombrarlo ni eliminarlo.";
            case 20061 -> "El sector ya tiene denuncias: no se puede pasar a otra comisaría porque esas denuncias quedarían en la comisaría anterior.";
            default -> null;
        };
    }
}
