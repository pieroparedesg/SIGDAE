package pe.edu.unmsm.sigdae.inbox;

/** Una accion rechazada por una regla de negocio, con el mensaje ya redactado para el usuario. */
public class AccionException extends Exception {
    public AccionException(String mensaje) {
        super(mensaje);
    }
}
