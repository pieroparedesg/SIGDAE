package pe.edu.unmsm.sigdae.inbox;

/** Un detective de la comisaria con sus casos activos (v_detective_workload) y el limite. */
public record DetectiveCarga(long id, String cip, String nombre, String rango, int activos, int limite) {
    public String iniciales() {
        String[] p = nombre.trim().split("\\s+");
        return ("" + p[0].charAt(0) + (p.length > 1 ? String.valueOf(p[1].charAt(0)) : "")).toUpperCase();
    }
    /** Color de la barra de carga: lleno (sin cupo), casi (queda uno) o vacío. */
    public String nivel() { return sinCupo() ? "lleno" : (activos >= limite - 1 ? "casi" : ""); }
    public int porciento() { return limite <= 0 ? 0 : Math.min(100, activos * 100 / limite); }
    public boolean sinCupo() { return activos >= limite; }
    public int libres() { return Math.max(0, limite - activos); }
}
