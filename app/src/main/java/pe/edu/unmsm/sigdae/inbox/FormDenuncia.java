package pe.edu.unmsm.sigdae.inbox;

/** Valores del formulario tal como llegan (texto), para validarlos y volver a mostrarlos. */
public record FormDenuncia(String modalidadId, String sectorId, String ocurrio, String direccion,
                           String descripcion, String denunciante, String nombres, String apellidos,
                           String dni, String telefono, String protegida, String monto, String monedaId,
                           String frecuencia, String latitud, String longitud, String canal) {

    public static FormDenuncia vacio() {
        // «Reservar la identidad» viene marcada por defecto (decision del usuario): solo en el formulario nuevo.
        return new FormDenuncia("", "", "", "", "", "identificado", "", "", "", "", "on", "", "", "", "", "", "");
    }

    public boolean esAnonimo() { return "anonimo".equals(denunciante); }
}
