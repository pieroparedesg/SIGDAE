package pe.edu.unmsm.sigdae.auth;

/** Roles de negocio. Cada uno tiene su usuario Oracle, su ruta propia y su icono del sprite. */
public enum Rol {
    MESA("mesa", "Mesa de denuncias", "Mesa", "clipboard-pen"),
    COMISARIO("comisario", "Comisario", "Comisario", "shield-user"),
    DETECTIVE("detective", "Detective", "Detective", "user-round-search"),
    ANALISTA("analista", "Analista", "Analista", "chart-no-axes-combined"),
    ADMIN("admin", "Administrador de datos", "Adm. datos", "database");

    private final String segmento;
    private final String etiqueta;
    private final String corto;
    private final String icono;

    Rol(String segmento, String etiqueta, String corto, String icono) {
        this.segmento = segmento;
        this.etiqueta = etiqueta;
        this.corto = corto;
        this.icono = icono;
    }

    /** Ruta base de las vistas del rol, por ejemplo {@code /mesa}. */
    public String ruta() { return "/" + segmento; }
    /** Pantalla de inicio del rol, por ejemplo {@code /mesa/inicio}: es a donde llega tras iniciar sesión. */
    public String inicio() { return ruta() + "/inicio"; }
    public String etiqueta() { return etiqueta; }
    /** Nombre corto para el chip de la cabecera en pantallas angostas. */
    public String corto() { return corto; }
    public String icono() { return icono; }
}
