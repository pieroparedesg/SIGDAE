package pe.edu.unmsm.sigdae.mapa;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;
import pe.edu.unmsm.sigdae.inbox.Horas;
import pe.edu.unmsm.sigdae.mapa.Resultados.Celda;
import pe.edu.unmsm.sigdae.mapa.Resultados.Conteo;
import pe.edu.unmsm.sigdae.mapa.Resultados.DenunciaMapa;
import pe.edu.unmsm.sigdae.mapa.Resultados.Poligono;

/**
 * Consultas del mapa del analista a pkg_crime_analytics, siempre con el pool y el usuario Oracle del rol analista
 * (que solo puede ejecutar ese paquete). Cada llamada abre y cierra su conexion y su cursor.
 */
@Repository
public class MapaRepository {

    private static final Rol ROL = Rol.ANALISTA;

    private final PoolsPorRol pools;

    public MapaRepository(PoolsPorRol pools) {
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

    // ---- parametros ---------------------------------------------------------------------------------------
    private static void largo(CallableStatement cs, int i, Long v) throws SQLException {
        if (v == null) {
            cs.setNull(i, Types.NUMERIC);
        } else {
            cs.setLong(i, v);
        }
    }

    private static void texto(CallableStatement cs, int i, String v) throws SQLException {
        if (v == null) {
            cs.setNull(i, Types.VARCHAR);
        } else {
            cs.setString(i, v);
        }
    }

    private static void instante(CallableStatement cs, int i, LocalDateTime v) throws SQLException {
        if (v == null) {
            cs.setNull(i, Types.TIMESTAMP);
        } else {
            cs.setTimestamp(i, Timestamp.valueOf(v));
        }
    }

    private static void area(CallableStatement cs, int desde, Area a) throws SQLException {
        cs.setBigDecimal(desde, BigDecimal.valueOf(a.minLat()));
        cs.setBigDecimal(desde + 1, BigDecimal.valueOf(a.minLon()));
        cs.setBigDecimal(desde + 2, BigDecimal.valueOf(a.maxLat()));
        cs.setBigDecimal(desde + 3, BigDecimal.valueOf(a.maxLon()));
    }

    // ---- listas -----------------------------------------------------------------------------------------------
    public List<Poligono> poligonos() throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.sector_polygons }", cs -> { }, rs -> {
            List<Poligono> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Poligono(rs.getLong("SECTOR_ID"), rs.getString("SECTOR_NAME"),
                        rs.getLong("POLICE_STATION_ID"), rs.getString("GEOJSON")));
            }
            return r;
        });
    }

    public List<Conteo> modalidades() throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.list_modalities }", cs -> { }, rs -> {
            List<Conteo> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Conteo(rs.getLong("ID"), rs.getString("NAME"), rs.getString("NAME"), 0));
            }
            return r;
        });
    }

    public List<Conteo> estados() throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.list_statuses }", cs -> { }, rs -> {
            List<Conteo> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Conteo(rs.getLong("ID"), rs.getString("NAME"), rs.getString("NAME"), 0));
            }
            return r;
        });
    }

    // ---- resumen ------------------------------------------------------------------------------------------------
    /** Total por sector (todos los sectores del conjunto filtrado, con 0 incluido). */
    public Map<Long, Long> conteosPorSector(FiltroMapa f) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.sector_counts(?, ?, ?, ?, ?) }", cs -> {
            largo(cs, 2, f.modalidadId());
            texto(cs, 3, f.estado());
            instante(cs, 4, f.desdeUtc());
            instante(cs, 5, f.hastaUtcExclusivo());
            largo(cs, 6, f.sectorId());
        }, rs -> {
            Map<Long, Long> r = new LinkedHashMap<>();
            while (rs.next()) {
                r.put(rs.getLong("SECTOR_ID"), rs.getLong("TOTAL"));
            }
            return r;
        });
    }

    /** Total y fechas (hora de Lima) del conjunto filtrado: [total, primera, ultima]. */
    public Object[] totales(FiltroMapa f) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.summary_totals(?, ?, ?, ?, ?) }", cs -> {
            largo(cs, 2, f.modalidadId());
            texto(cs, 3, f.estado());
            instante(cs, 4, f.desdeUtc());
            instante(cs, 5, f.hastaUtcExclusivo());
            largo(cs, 6, f.sectorId());
        }, rs -> {
            rs.next();
            return new Object[] {rs.getLong("TOTAL"), Horas.aLima(rs.getObject("FIRST_REGISTERED_AT", LocalDateTime.class)),
                    Horas.aLima(rs.getObject("LAST_REGISTERED_AT", LocalDateTime.class))};
        });
    }

    /** Desglose por modalidad: ignora el filtro de modalidad para mostrar que pasaria al cambiarlo. */
    public List<Conteo> porModalidad(FiltroMapa f) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.summary_by_modality(?, ?, ?, ?) }", cs -> {
            texto(cs, 2, f.estado());
            instante(cs, 3, f.desdeUtc());
            instante(cs, 4, f.hastaUtcExclusivo());
            largo(cs, 5, f.sectorId());
        }, rs -> {
            List<Conteo> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Conteo(rs.getLong("ID"), rs.getString("NAME"), rs.getString("NAME"), rs.getLong("TOTAL")));
            }
            return r;
        });
    }

    /** Desglose por estado: ignora el filtro de estado. */
    public List<Conteo> porEstado(FiltroMapa f) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.summary_by_status(?, ?, ?, ?) }", cs -> {
            largo(cs, 2, f.modalidadId());
            instante(cs, 3, f.desdeUtc());
            instante(cs, 4, f.hastaUtcExclusivo());
            largo(cs, 5, f.sectorId());
        }, rs -> {
            List<Conteo> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Conteo(rs.getLong("ID"), rs.getString("NAME"), rs.getString("NAME"), rs.getLong("TOTAL")));
            }
            return r;
        });
    }

    // ---- mapa ------------------------------------------------------------------------------------------------------
    public List<Celda> celdas(Area a, int columnas, FiltroMapa f) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.map_cells(?, ?, ?, ?, ?, ?, ?, ?, ?, ?) }", cs -> {
            area(cs, 2, a);
            cs.setInt(6, columnas);
            largo(cs, 7, f.modalidadId());
            texto(cs, 8, f.estado());
            instante(cs, 9, f.desdeUtc());
            instante(cs, 10, f.hastaUtcExclusivo());
            largo(cs, 11, f.sectorId());
        }, rs -> {
            List<Celda> r = new ArrayList<>();
            while (rs.next()) {
                long total = rs.getLong("TOTAL");
                r.add(new Celda(rs.getDouble("LATITUDE"), rs.getDouble("LONGITUDE"), total,
                        total == 1 ? rs.getLong("SINGLE_ID") : null,
                        new double[] {rs.getDouble("CELL_MIN_LAT"), rs.getDouble("CELL_MIN_LON"),
                                rs.getDouble("CELL_MAX_LAT"), rs.getDouble("CELL_MAX_LON")}));
            }
            return r;
        });
    }

    public List<Conteo> areaPorModalidad(Area a, FiltroMapa f) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.area_by_modality(?, ?, ?, ?, ?, ?, ?, ?, ?) }", cs -> {
            area(cs, 2, a);
            largo(cs, 6, f.modalidadId());
            texto(cs, 7, f.estado());
            instante(cs, 8, f.desdeUtc());
            instante(cs, 9, f.hastaUtcExclusivo());
            largo(cs, 10, f.sectorId());
        }, rs -> {
            List<Conteo> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Conteo(rs.getLong("MODALITY_ID"), rs.getString("NAME"), rs.getString("NAME"), rs.getLong("TOTAL")));
            }
            return r;
        });
    }

    /** Las denuncias mas recientes del rectangulo; el mapeo a texto lo hace el controlador. */
    public List<Object[]> areaDenuncias(Area a, FiltroMapa f, int limite) throws SQLException {
        return consultar("{ ? = call sigdae.pkg_crime_analytics.area_complaints(?, ?, ?, ?, ?, ?, ?, ?, ?, ?) }", cs -> {
            area(cs, 2, a);
            largo(cs, 6, f.modalidadId());
            texto(cs, 7, f.estado());
            instante(cs, 8, f.desdeUtc());
            instante(cs, 9, f.hastaUtcExclusivo());
            largo(cs, 10, f.sectorId());
            cs.setInt(11, limite);
        }, rs -> {
            List<Object[]> r = new ArrayList<>();
            while (rs.next()) {
                r.add(new Object[] {rs.getLong("COMPLAINT_ID"),
                        Horas.aLima(rs.getObject("REGISTERED_AT", LocalDateTime.class)), rs.getString("STATUS"),
                        rs.getString("MODALITY"), rs.getString("SECTOR_NAME"), rs.getDouble("LATITUDE"),
                        rs.getDouble("LONGITUDE")});
            }
            return r;
        });
    }

    /** Conveniencia para armar DenunciaMapa desde una fila de {@link #areaDenuncias}. */
    static DenunciaMapa denuncia(Object[] f, String estado, String color, String modalidad, String fecha, int anio) {
        return new DenunciaMapa((Long) f[0], anio, fecha, (String) f[2], estado, color, modalidad, (String) f[4],
                (Double) f[5], (Double) f[6]);
    }
}
