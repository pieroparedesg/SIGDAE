package pe.edu.unmsm.sigdae.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import java.sql.Connection;
import java.util.EnumMap;
import java.util.Map;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.auth.Rol;

/**
 * Un pool HikariCP pequeno por rol, cada uno con su usuario Oracle, de modo que la base aplique
 * los grants de ese rol. Se crean a mano (sin DataSource automatico de Spring).
 */
@Component
public class PoolsPorRol {

    private static final Logger log = LoggerFactory.getLogger(PoolsPorRol.class);
    private final Map<Rol, HikariDataSource> pools = new EnumMap<>(Rol.class);

    public PoolsPorRol(SigdaeProperties props) {
        SigdaeProperties.Db db = props.db();
        if (db == null || db.url() == null || db.roles() == null) {
            throw new IllegalStateException("Falta sigdae.db (url y roles) en application.yml");
        }
        if (db.poolMax() < 3 || db.poolMax() > 5) {
            throw new IllegalStateException("sigdae.db.pool-max debe estar entre 3 y 5");
        }
        for (Rol rol : Rol.values()) {
            SigdaeProperties.RolDb r = db.roles().get(rol);
            if (r == null || r.user() == null || r.password() == null) {
                throw new IllegalStateException("Falta el usuario Oracle del rol " + rol + " en sigdae.db.roles");
            }
            HikariConfig cfg = new HikariConfig();
            cfg.setPoolName("sigdae-" + rol.name().toLowerCase());
            cfg.setJdbcUrl(db.url());
            cfg.setUsername(r.user());
            cfg.setPassword(r.password());
            cfg.setMaximumPoolSize(db.poolMax());
            cfg.setMinimumIdle(0);                 // no abre conexiones hasta que alguien entre
            cfg.setConnectionTimeout(8_000);       // margen para el primer acceso en frio; el login reintenta una vez
            cfg.setValidationTimeout(3_000);
            cfg.setInitializationFailTimeout(-1);  // la app arranca aunque Oracle este apagado
            pools.put(rol, new HikariDataSource(cfg));
            log.info("Pool creado para el rol {} (usuario Oracle {}, max {})", rol, r.user(), db.poolMax());
        }
    }

    /**
     * Abre una conexion por rol al terminar de arrancar, en un hilo aparte: asi el primer inicio de
     * sesion no paga el costo del arranque en frio. Si Oracle esta apagado solo se registra un aviso.
     */
    @EventListener(ApplicationReadyEvent.class)
    void calentar() {
        Thread t = new Thread(() -> pools.forEach((rol, ds) -> {
            long ini = System.nanoTime();
            try (Connection cn = ds.getConnection()) {
                log.info("Pool del rol {} calentado en {} ms", rol, (System.nanoTime() - ini) / 1_000_000);
            } catch (Exception e) {
                log.warn("No se pudo calentar el pool del rol {} ({}); se reintentara en el primer acceso",
                        rol, e.getClass().getSimpleName());
            }
        }), "sigdae-calentar-pools");
        t.setDaemon(true);
        t.start();
    }

    public DataSource de(Rol rol) { return pools.get(rol); }

    public String usuarioOracle(Rol rol) { return pools.get(rol).getUsername(); }

    @PreDestroy
    void cerrar() { pools.values().forEach(HikariDataSource::close); }
}
