package pe.edu.unmsm.sigdae.inbox;

/** Error de negocio al registrar, con un mensaje ya redactado para el usuario. */
public class RegistroException extends Exception {
    public RegistroException(String mensaje) {
        super(mensaje);
    }
}
