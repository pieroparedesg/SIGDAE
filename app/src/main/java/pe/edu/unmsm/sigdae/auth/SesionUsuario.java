package pe.edu.unmsm.sigdae.auth;

import java.io.Serializable;

/** Lo unico que se guarda en la sesion HTTP: nunca la clave. */
public record SesionUsuario(String usuario, Rol rol, Long oficialId, String nombre, String lugar,
                            String usuarioOracle) implements Serializable {
    public static final String ATRIBUTO = "sigdae.sesion";

    /**
     * Iniciales para el avatar: «Sub. Carla Mendoza Ríos» -> CM, «Cmdte. PNP Raúl Herrera Soto» -> RH
     * (se omite el grado; inicial del nombre y del primer apellido).
     */
    public String iniciales() {
        java.util.List<String> p = new java.util.ArrayList<>();
        for (String t : nombre.trim().split("\s+")) {
            if (!GRADOS.contains(t)) p.add(t);
        }
        if (p.size() < 2) return nombre.substring(0, Math.min(2, nombre.length())).toUpperCase();
        return ("" + p.get(0).charAt(0) + p.get(1).charAt(0)).toUpperCase();
    }

    private static final java.util.Set<String> GRADOS = java.util.Set.of("Sub.", "Cmdte.", "PNP", "S1", "S2", "Cap.",
            "Téc.", "Sgto.", "Tte.", "Cmdt.", "Crnl.", "May.");
}
