package pe.edu.unmsm.sigdae.auth;

/** Roles de negocio. Cada uno tiene su usuario Oracle, su ruta propia y su icono del sprite. */
public enum Rol {
    MESA("mesa", "Mesa de denuncias", "clipboard-pen"),
    COMISARIO("comisario", "Comisario", "shield-user"),
    DETECTIVE("detective", "Detective", "user-round-search"),
    ANALISTA("analista", "Analista", "chart-no-axes-combined"),
    ADMIN("admin", "Administrador de datos", "database");

    private final String segmento;
    private final String etiqueta;
    private final String icono;

    Rol(String segmento, String etiqueta, String icono) {
        this.segmento = segmento;
        this.etiqueta = etiqueta;
        this.icono = icono;
    }

    /** Ruta base de las vistas del rol, por ejemplo {@code /mesa}. */
    public String ruta() { return "/" + segmento; }
    public String etiqueta() { return etiqueta; }
    public String icono() { return icono; }
}
