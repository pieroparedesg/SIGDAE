package pe.edu.unmsm.sigdae.auth;

import java.io.Serializable;

/** Lo unico que se guarda en la sesion HTTP: nunca la clave. */
public record SesionUsuario(String usuario, Rol rol, Long oficialId, String nombre, String lugar,
                            String usuarioOracle) implements Serializable {
    public static final String ATRIBUTO = "sigdae.sesion";

    /** Iniciales del nombre (ultimas dos palabras) para el avatar de la cabecera. */
    public String iniciales() {
        String[] p = nombre.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, p.length - 2); i < p.length; i++) {
            sb.append(Character.toUpperCase(p[i].charAt(0)));
        }
        return sb.toString();
    }
}
