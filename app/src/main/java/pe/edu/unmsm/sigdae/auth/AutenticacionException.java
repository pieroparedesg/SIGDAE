package pe.edu.unmsm.sigdae.auth;

/** Fallo de inicio de sesion con un mensaje ya redactado para mostrar al usuario. */
public class AutenticacionException extends RuntimeException {
    public AutenticacionException(String mensajeParaUsuario) {
        super(mensajeParaUsuario);
    }
}
