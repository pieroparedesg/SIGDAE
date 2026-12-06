package pe.edu.unmsm.sigdae.admin;

/** Regla de negocio o restriccion de la base, con el mensaje ya redactado para el usuario. */
public class AdminException extends Exception {
    public AdminException(String mensaje) {
        super(mensaje);
    }
}
