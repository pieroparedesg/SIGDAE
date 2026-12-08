package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Catalogo;
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Division;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.admin.Datos.Pagina;
import pe.edu.unmsm.sigdae.admin.Datos.Sector;

/**
 * Resumen del administrador de datos (inicio, campana y vistas «por revisar»). Solo usa las funciones de lectura de
 * pkg_admin_query. Se guarda unos minutos y se descarta cuando la aplicacion escribe algo.
 */
@Component
public class PanelAdmin {

    private static final long VIGENCIA_MS = 5 * 60_000L;
    private static final int PAGINA = 100;   // tope del paquete

    public record Panel(Map<Catalogo, List<Item>> catalogos, List<Comisaria> comisarias, List<Division> divisiones,
                        int oficialesActivos, int oficialesInactivos, int sectores, List<Comisaria> sinSectores,
                        List<Comisaria> sinOficiales, List<Comisaria> sinComandante, List<Oficial> inactivosConCasos,
                        int repetidos, List<Sector> listaSectores) {
        public int valores() {
            return catalogos.values().stream().mapToInt(List::size).sum();
        }

        /** Cuantos asuntos distintos hay por revisar. */
        public int pendientes() {
            return (sinSectores.isEmpty() ? 0 : 1) + (sinOficiales.isEmpty() ? 0 : 1)
                    + (sinComandante.isEmpty() ? 0 : 1) + (inactivosConCasos.isEmpty() ? 0 : 1) + (repetidos == 0 ? 0 : 1);
        }
    }

    private interface Lector<T> {
        Pagina<T> leer(int pagina) throws SQLException;
    }

    private final AdminRepository repo;
    private Panel panel;
    private long cuando;
    private long version = -1;

    private final Nomina nomina;

    public PanelAdmin(AdminRepository repo, Nomina nomina) {
        this.repo = repo;
        this.nomina = nomina;
    }

    public synchronized Panel datos() throws SQLException {
        long ahora = System.currentTimeMillis();
        if (panel == null || version != repo.version() || ahora - cuando > VIGENCIA_MS) {
            long v = repo.version();
            panel = calcular();
            version = v;
            cuando = ahora;
        }
        return panel;
    }

    private Panel calcular() throws SQLException {
        Map<Catalogo, List<Item>> catalogos = new EnumMap<>(Catalogo.class);
        for (Catalogo c : Catalogo.values()) {
            catalogos.put(c, repo.catalogo(c));
        }
        List<Comisaria> comisarias = todas(p -> repo.comisarias(null, null, p, PAGINA));
        List<Sector> sectores = todas(p -> repo.sectores(null, null, p, PAGINA));
        Nomina.Datos n = nomina.datos();
        Set<Long> conComandante = n.oficiales().stream()
                .filter(o -> "COMMANDER".equals(o.rango()) && "ACTIVE".equals(o.estado()))
                .map(Oficial::comisariaId).collect(Collectors.toSet());
        int activos = (int) n.oficiales().stream().filter(o -> "ACTIVE".equals(o.estado())).count();
        return new Panel(catalogos, comisarias, repo.divisiones(), activos, n.oficiales().size() - activos,
                sectores.size(),
                comisarias.stream().filter(c -> c.sectores() == 0).toList(),
                comisarias.stream().filter(c -> c.oficiales() == 0).toList(),
                comisarias.stream().filter(c -> !conComandante.contains(c.id())).toList(),
                n.oficiales().stream().filter(o -> !"ACTIVE".equals(o.estado()) && o.casosActivos() > 0).toList(),
                n.repetidos().size(), sectores);
    }

    private static <T> List<T> todas(Lector<T> lector) throws SQLException {
        List<T> r = new ArrayList<>();
        for (int p = 1; p <= 50; p++) {
            Pagina<T> pag = lector.leer(p);
            r.addAll(pag.filas());
            if (pag.filas().isEmpty() || r.size() >= pag.total()) {
                break;
            }
        }
        return r;
    }
}
