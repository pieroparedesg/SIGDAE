package pe.edu.unmsm.sigdae.web;

import java.sql.SQLException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.admin.Datos.Pagina;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/**
 * La nomina completa en memoria, para ordenar columnas, buscar por CIP exacto y contar homonimos sin consultas nuevas:
 * se lee comisaria por comisaria con pkg_admin_query.list_officers. Se descarta cuando la aplicacion escribe algo y,
 * en todo caso, a los 5 minutos.
 */
@Component
public class Nomina {

    private static final Logger log = LoggerFactory.getLogger(Nomina.class);
    private static final long VIGENCIA_MS = 5 * 60_000L;
    private static final int PAGINA = 100;   // tope del paquete
    private static final int HILOS = 3;      // el pool del rol tiene 4 conexiones

    public record Datos(List<Oficial> oficiales, Set<Long> repetidos) { }

    private final AdminRepository repo;
    private Datos datos;
    private long cuando;
    private long version = -1;

    public Nomina(AdminRepository repo) {
        this.repo = repo;
    }

    public synchronized Datos datos() throws SQLException {
        long ahora = System.currentTimeMillis();
        if (datos == null || version != repo.version() || ahora - cuando > VIGENCIA_MS) {
            long v = repo.version();
            List<Oficial> todos = leer();
            datos = new Datos(todos, repetidos(todos));
            version = v;
            cuando = System.currentTimeMillis();
            log.info("Nómina leída: {} oficiales en {} ms", todos.size(), cuando - ahora);
        }
        return datos;
    }

    private List<Oficial> leer() throws SQLException {
        ExecutorService hilos = Executors.newFixedThreadPool(HILOS);
        try {
            List<Future<List<Oficial>>> pendientes = new ArrayList<>();
            for (Opcion c : repo.opcionesComisarias()) {
                pendientes.add(hilos.submit(() -> deComisaria(c.id())));
            }
            List<Oficial> r = new ArrayList<>();
            for (Future<List<Oficial>> f : pendientes) {
                r.addAll(f.get());
            }
            r.sort(Comparator.comparingLong(Oficial::comisariaId).thenComparing(o -> plano(o.apellidos()))
                    .thenComparing(o -> plano(o.nombres())).thenComparingLong(Oficial::id));
            return List.copyOf(r);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof SQLException s) {
                throw s;
            }
            throw new IllegalStateException("No se pudo leer la nómina", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("Lectura de la nómina interrumpida");
        } finally {
            hilos.shutdownNow();
        }
    }

    private List<Oficial> deComisaria(long id) throws SQLException {
        List<Oficial> r = new ArrayList<>();
        for (int p = 1; p <= 100; p++) {
            Pagina<Oficial> pag = repo.oficiales(id, null, null, null, null, p, PAGINA);
            r.addAll(pag.filas());
            if (pag.filas().isEmpty() || r.size() >= pag.total()) {
                break;
            }
        }
        return r;
    }

    /** Oficiales que comparten nombres y apellidos con otro de su misma comisaria. */
    static Set<Long> repetidos(List<Oficial> todos) {
        Map<String, List<Long>> grupos = new HashMap<>();
        for (Oficial o : todos) {
            grupos.computeIfAbsent(o.comisariaId() + "|" + o.nombres().toUpperCase() + "|" + o.apellidos().toUpperCase(),
                    k -> new ArrayList<>()).add(o.id());
        }
        return grupos.values().stream().filter(g -> g.size() > 1).flatMap(List::stream).collect(Collectors.toSet());
    }

    /** Texto sin tildes y en minusculas, para comparar y buscar. */
    static String plano(String t) {
        return t == null ? "" : Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }

    /**
     * Busqueda: si el texto es el CIP de alguien (o solo digitos), coincidencia exacta de CIP; si no, parte del nombre.
     */
    static List<Oficial> buscar(List<Oficial> todos, String q) {
        String t = q == null ? "" : q.trim();
        if (t.isEmpty()) {
            return todos;
        }
        boolean digitos = t.matches("\\d+");
        List<Oficial> exactos = todos.stream()
                .filter(o -> o.cip().equalsIgnoreCase(t) || (digitos && sinCeros(o.cip()).equals(sinCeros(t)))).toList();
        if (digitos || !exactos.isEmpty()) {
            return exactos;
        }
        // cada palabra puede ser un nombre o cualquiera de los dos apellidos
        String[] palabras = plano(t).split("\\s+");
        return todos.stream().filter(o -> {
            String nombre = plano(o.nombreCompleto());
            return java.util.Arrays.stream(palabras).allMatch(nombre::contains);
        }).toList();
    }

    private static String sinCeros(String s) {
        return s.replaceFirst("^0+(?!$)", "");
    }
}
