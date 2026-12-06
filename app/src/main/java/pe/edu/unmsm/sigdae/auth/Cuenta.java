package pe.edu.unmsm.sigdae.auth;

/**
 * Cuenta de demostracion para el login. {@code clave} solo viene con valor cuando
 * sigdae.demo.autocompletar esta activo; en caso contrario es null y no llega al HTML.
 */
public record Cuenta(String usuario, Rol rol, Long oficialId, String nombre, String lugar, String clave) {
    @Override public String toString() { return "Cuenta[usuario=" + usuario + ", rol=" + rol + ", clave=***]"; }
}
