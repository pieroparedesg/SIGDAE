package pe.edu.unmsm.sigdae.inbox;

/** Valores del formulario tal como llegan (texto), para validarlos y volver a mostrarlos. */
public record FormDenuncia(String modalidadId, String sectorId, String ocurrio, String direccion,
                           String descripcion, String denunciante, String nombres, String apellidos,
                           String dni, String telefono, String protegida, String monto, String monedaId,
                           String frecuencia) {

    public static FormDenuncia vacio() {
        return new FormDenuncia("", "", "", "", "", "identificado", "", "", "", "", null, "", "", "");
    }

    public boolean esAnonimo() { return "anonimo".equals(denunciante); }
}
