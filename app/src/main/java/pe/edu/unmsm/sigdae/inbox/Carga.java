package pe.edu.unmsm.sigdae.inbox;

/** Casos activos del detective y el maximo permitido (RN11). */
public record Carga(int activos, int limite) {
    public boolean llena() { return activos >= limite; }
}
