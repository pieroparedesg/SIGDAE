package pe.edu.unmsm.sigdae.inbox;

/** Un detective de la comisaria con sus casos activos (v_detective_workload) y el limite. */
public record DetectiveCarga(long id, String cip, String nombre, String rango, int activos, int limite) {
    public boolean sinCupo() { return activos >= limite; }
    public int libres() { return Math.max(0, limite - activos); }
}
