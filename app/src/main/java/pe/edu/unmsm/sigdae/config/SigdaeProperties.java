package pe.edu.unmsm.sigdae.config;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import pe.edu.unmsm.sigdae.auth.Rol;

/** Configuracion {@code sigdae.*} de application.yml. Los toString no exponen claves. */
@ConfigurationProperties("sigdae")
public record SigdaeProperties(Db db, Map<String, CuentaCfg> cuentas, Demo demo) {

    /** Ayudas de demostracion del login. Desactivar en produccion (sigdae.demo.autocompletar=false). */
    public record Demo(@DefaultValue("false") boolean autocompletar) { }


    public record Db(String url, @DefaultValue("3") int poolMax, Map<Rol, RolDb> roles) { }

    /** Usuario Oracle que usa un rol. */
    public record RolDb(String user, String password) {
        @Override public String toString() { return "RolDb[user=" + user + ", password=***]"; }
    }

    /** Cuenta de demostracion: quien inicia sesion, con que rol y que oficial es. */
    public record CuentaCfg(String clave, Rol rol, Long oficialId, String nombre, String lugar) {
        @Override public String toString() { return "CuentaCfg[rol=" + rol + ", oficialId=" + oficialId + ", clave=***]"; }
    }
}
