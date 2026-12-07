package pe.edu.unmsm.sigdae.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pe.edu.unmsm.sigdae.config.PoolsPorRol;
import pe.edu.unmsm.sigdae.config.SigdaeProperties;
import pe.edu.unmsm.sigdae.config.SigdaeProperties.CuentaCfg;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    static final String MSG_CREDENCIALES = "Usuario o contraseña incorrectos. Verifique los datos e intente nuevamente.";
    static final String MSG_CUENTA_BD = "La cuenta de base de datos asignada a su rol está bloqueada o vencida. Comuníquese con la Mesa de ayuda de TI (anexo 4120).";
    static final String MSG_BD = "No se pudo conectar con la base de datos. Intente nuevamente en unos minutos o comuníquese con la Mesa de ayuda de TI (anexo 4120).";

    private final Map<String, CuentaCfg> cuentas;
    private final PoolsPorRol pools;
    private final boolean autocompletar;

    public AuthService(SigdaeProperties props, PoolsPorRol pools) {
        this.cuentas = props.cuentas() == null ? Map.of() : props.cuentas();
        this.pools = pools;
        this.autocompletar = props.demo() != null && props.demo().autocompletar();
        this.cuentas.forEach((u, c) -> {
            if (c.rol() == null || c.clave() == null || c.clave().isBlank()) {
                throw new IllegalStateException("La cuenta " + u + " necesita rol y clave en sigdae.cuentas");
            }
        });
    }

    /** True si el login rellena usuario y clave al elegir una cuenta de demostracion. */
    public boolean autocompletarDemo() {
        return autocompletar;
    }

    /** Cuentas de demostracion para el login. Con sigdae.demo.autocompletar=false la lista va vacia: no se muestran ni se rellenan. */
    public List<Cuenta> cuentasDemo() {
        if (!autocompletar) {
            return List.of();
        }
        return cuentas.entrySet().stream()
                .map(e -> new Cuenta(e.getKey(), e.getValue().rol(), e.getValue().oficialId(), e.getValue().nombre(), e.getValue().lugar(),
                        autocompletar ? e.getValue().clave() : null))
                .sorted((a, b) -> a.rol().compareTo(b.rol()))
                .toList();
    }

    /**
     * Valida usuario y clave contra las cuentas de application.yml y comprueba con una conexion de
     * prueba que el usuario Oracle del rol esta operativo.
     */
    public SesionUsuario autenticar(String usuario, String clave) {
        String u = usuario == null ? "" : usuario.trim().toLowerCase(Locale.ROOT);
        String c = clave == null ? "" : clave;
        CuentaCfg cfg = cuentas.get(u);
        // Se compara siempre, exista o no la cuenta, para no revelar cual de los dos datos fallo.
        boolean claveOk = igualesEnTiempoConstante(cfg == null ? "-" : cfg.clave(), c);
        if (cfg == null || !claveOk) {
            log.warn("Inicio de sesion rechazado (usuario o clave invalidos)");
            throw new AutenticacionException(MSG_CREDENCIALES);
        }
        String oracle = probarConexion(cfg.rol());
        log.info("Inicio de sesion correcto: cuenta {} con rol {}", u, cfg.rol());
        return new SesionUsuario(u, cfg.rol(), cfg.oficialId(), cfg.nombre(), cfg.lugar(), oracle);
    }

    /** Abre una conexion con el usuario Oracle del rol y devuelve el usuario real de la sesion. */
    private String probarConexion(Rol rol) {
        try {
            return intentarConexion(rol);
        } catch (SQLException e) {
            if (!esTransitorio(e)) {
                throw errorConexion(rol, e);
            }
            log.warn("Fallo transitorio al abrir la conexion de prueba del rol {} ({}); se reintenta una vez", rol, detalle(e));
            try {
                Thread.sleep(500);
                return intentarConexion(rol);
            } catch (SQLException e2) {
                throw errorConexion(rol, e2);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new AutenticacionException(MSG_BD);
            }
        }
    }

    private AutenticacionException errorConexion(Rol rol, SQLException e) {
        // Solo se registra el codigo ORA y el rol; nunca el mensaje completo ni las claves.
        log.warn("No se pudo abrir la conexion de prueba del rol {} ({})", rol, detalle(e));
        return new AutenticacionException(switch (codigoOracle(e)) {
            case 1017, 28000, 28001, 28002, 28011 -> MSG_CUENTA_BD;
            default -> MSG_BD;
        });
    }

    private static String detalle(SQLException e) {
        int ora = codigoOracle(e);
        return ora != 0 ? "ORA-" + String.format("%05d", ora) : e.getClass().getSimpleName();
    }

    /** Errores que pueden desaparecer al reintentar: tiempo de espera del pool, listener o servicio levantando. */
    private static boolean esTransitorio(SQLException e) {
        for (Throwable x = e; x != null; x = x.getCause()) {
            if (x instanceof java.sql.SQLTransientException || x instanceof java.sql.SQLRecoverableException) {
                return true;
            }
            if (x instanceof SQLException s) {
                switch (s.getErrorCode()) {
                    case 1033, 1034, 1089, 3113, 3114, 12505, 12514, 12516, 12518, 12519, 12520, 12521, 12541, 17002, 17008 -> { return true; }
                    default -> { }
                }
            }
        }
        return false;
    }

    private String intentarConexion(Rol rol) throws SQLException {
        try (Connection cn = pools.de(rol).getConnection();
             PreparedStatement ps = cn.prepareStatement("SELECT SYS_CONTEXT('USERENV','SESSION_USER') FROM dual");
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            String real = rs.getString(1);
            if (real == null || !real.equalsIgnoreCase(pools.usuarioOracle(rol))) {
                log.error("La conexion del rol {} no corresponde a su usuario Oracle", rol);
                throw new AutenticacionException(MSG_BD);
            }
            return real;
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

    private static boolean igualesEnTiempoConstante(String a, String b) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return MessageDigest.isEqual(sha.digest(a.getBytes(StandardCharsets.UTF_8)),
                                         sha.digest(b.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
