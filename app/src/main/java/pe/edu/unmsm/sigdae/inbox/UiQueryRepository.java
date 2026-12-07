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

/** Consultas de solo lectura de pkg_ui_query (script 37) con JDBC puro y el usuario Oracle del rol. */
@Repository
public class UiQueryRepository {

    /** Una fila de la bandeja con prioridad, observacion y espera. {@code estado} es el codigo del catalogo. */
    public record Fila(long id, LocalDateTime registrada, String estado, boolean observada, String observacion,
                       String modalidad, String sector, String denunciante, BigDecimal monto, String moneda,
                       String direccion, String prioridad, LocalDateTime enEstadoDesde, String detective,
                       String solicitudPendiente) {
        public int anio() { return registrada.getYear(); }
    }

    public record Pagina(List<Fila> filas, int total, int pagina, int tamano) {
        public int desde() { return filas.isEmpty() ? 0 : (pagina - 1) * tamano + 1; }
        public int hasta() { return (pagina - 1) * tamano + filas.size(); }
        public int paginas() { return Math.max(1, (total + tamano - 1) / tamano); }
        public boolean hayAnterior() { return pagina > 1; }
        public boolean haySiguiente() { return pagina < paginas(); }
    }

    /** Movimientos de hoy y de ayer (hora de Lima) de la comisaria. */
    public record Movimientos(int registradasHoy, int registradasAyer, int observadasHoy, int corregidasHoy,
                              int validadasHoy, int cerradasHoy) { }

    public record SectorGeo(long id, String nombre, String geojson) { }

    public record PuntoDenuncia(long id, double lat, double lon, String modalidad, String estado, String prioridad) { }

    /** Una fila del libro de ocurrencias; el folio es status_history.id. */
    public record EntradaLibro(long folio, LocalDateTime fecha, long denunciaId, String accion, String nombre,
                               String apellido, String rango, String nota) { }

    public record AvisoBd(String tipo, long denunciaId, LocalDateTime fecha, String detalle) { }

    private final PoolsPorRol pools;

    public UiQueryRepository(PoolsPorRol pools) {
        this.pools = pools;
    }

    public Pagina buscar(Rol rol, long oficialId, String estado, String texto, Long modalidadId, int pagina, int tamano)
            throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.search_inbox(?, ?, ?, ?, ?, ?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            texto(cs, 3, estado);
            texto(cs, 4, texto);
            if (modalidadId == null) cs.setNull(5, Types.NUMERIC); else cs.setLong(5, modalidadId);
            cs.setInt(6, (pagina - 1) * tamano);
            cs.setInt(7, tamano);
            cs.execute();
            List<Fila> filas = new ArrayList<>();
            int total = 0;
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    total = rs.getInt("TOTAL_ROWS");
                    filas.add(new Fila(rs.getLong("COMPLAINT_ID"), lima(rs, "REGISTERED_AT"), rs.getString("STATUS"),
                            "Y".equals(rs.getString("OBSERVED")), TextoReparador.reparar(rs.getString("OBSERVATION")), rs.getString("MODALITY"),
                            rs.getString("SECTOR_NAME"), rs.getString("COMPLAINANT_NAME"), rs.getBigDecimal("DEMANDED_AMOUNT"),
                            rs.getString("CURRENCY_CODE"), TextoReparador.reparar(rs.getString("INCIDENT_ADDRESS")), rs.getString("PRIORITY"),
                            lima(rs, "STATE_SINCE"), rs.getString("DETECTIVE_NAME"), rs.getString("PENDING_REQUEST")));
                }
            }
            return new Pagina(filas, total, pagina, tamano);
        }
    }

    /** Totales por estado del catalogo mas OBSERVED, WAITING_VALIDATION e IN_PROGRESS, en ese orden. */
    public Map<String, Integer> conteos(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.count_by_status_v2(?) }")) {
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

    /** Denuncias registradas por dia de Lima, el mas antiguo primero (el ultimo es hoy). */
    public List<Integer> registradasPorDia(Rol rol, long oficialId, int dias) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.registered_by_day(?, ?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setInt(3, dias);
            cs.execute();
            List<Integer> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(rs.getInt("TOTAL"));
                }
            }
            return r;
        }
    }

    /** Denuncias registradas por semana de Lima (lunes a domingo), la mas antigua primero (script 39, pkg_ui_trends). */
    public List<Integer> registradasPorSemana(Rol rol, long oficialId, int semanas) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_trends.registered_by_week(?, ?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setInt(3, semanas);
            cs.execute();
            List<Integer> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(rs.getInt("TOTAL"));
                }
            }
            return r;
        }
    }

    public Movimientos movimientos(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.day_movements(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                rs.next();
                return new Movimientos(rs.getInt("REGISTERED_TODAY"), rs.getInt("REGISTERED_YESTERDAY"),
                        rs.getInt("OBSERVED_TODAY"), rs.getInt("CORRECTED_TODAY"), rs.getInt("VALIDATED_TODAY"),
                        rs.getInt("CLOSED_TODAY"));
            }
        }
    }

    public List<SectorGeo> sectoresGeoJson(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.list_station_sectors_geojson(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            List<SectorGeo> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new SectorGeo(rs.getLong("SECTOR_ID"), rs.getString("SECTOR_NAME"), rs.getString("GEOJSON")));
                }
            }
            return r;
        }
    }

    public List<PuntoDenuncia> puntos(Rol rol, long oficialId, int limite) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.list_station_points(?, ?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setInt(3, limite);
            cs.execute();
            List<PuntoDenuncia> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new PuntoDenuncia(rs.getLong("COMPLAINT_ID"), rs.getDouble("LATITUDE"), rs.getDouble("LONGITUDE"),
                            rs.getString("MODALITY"), rs.getString("STATUS"), rs.getString("PRIORITY")));
                }
            }
            return r;
        }
    }

    public List<EntradaLibro> libro(Rol rol, long oficialId, int limite) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.list_station_log(?, ?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.setInt(3, limite);
            cs.execute();
            List<EntradaLibro> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new EntradaLibro(rs.getLong("HISTORY_ID"), lima(rs, "CHANGED_AT"), rs.getLong("COMPLAINT_ID"),
                            rs.getString("ACTION"), rs.getString("FIRST_NAME"), rs.getString("LAST_NAME"),
                            rs.getString("RANK_NAME"), TextoReparador.reparar(rs.getString("REMARKS"))));
                }
            }
            return r;
        }
    }

    public List<AvisoBd> avisos(Rol rol, long oficialId) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             CallableStatement cs = cn.prepareCall("{ ? = call sigdae.pkg_ui_query.list_notifications(?) }")) {
            cs.registerOutParameter(1, Types.REF_CURSOR);
            cs.setLong(2, oficialId);
            cs.execute();
            List<AvisoBd> r = new ArrayList<>();
            try (ResultSet rs = (ResultSet) cs.getObject(1)) {
                while (rs.next()) {
                    r.add(new AvisoBd(rs.getString("KIND"), rs.getLong("COMPLAINT_ID"), lima(rs, "EVENT_AT"), TextoReparador.reparar(rs.getString("DETAIL"))));
                }
            }
            return r;
        }
    }

    private static void texto(CallableStatement cs, int i, String v) throws SQLException {
        if (v == null || v.isBlank()) cs.setNull(i, Types.VARCHAR); else cs.setString(i, v);
    }

    private static LocalDateTime lima(ResultSet rs, String col) throws SQLException {
        return Horas.aLima(rs.getObject(col, LocalDateTime.class));
    }

}
