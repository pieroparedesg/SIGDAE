package pe.edu.unmsm.sigdae.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** Token anti-CSRF por sesion: se crea al iniciar sesion y viaja en un campo oculto de cada formulario POST. */
public final class Csrf {
    public static final String ATRIBUTO = "sigdae.csrf";
    public static final String PARAMETRO = "_csrf";
    private static final SecureRandom AZAR = new SecureRandom();

    private Csrf() { }

    public static String nuevo() {
        byte[] b = new byte[32];
        AZAR.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static boolean valido(HttpServletRequest req) {
        HttpSession s = req.getSession(false);
        String esperado = s == null ? null : (String) s.getAttribute(ATRIBUTO);
        String recibido = req.getParameter(PARAMETRO);
        return esperado != null && recibido != null && MessageDigest.isEqual(
                esperado.getBytes(StandardCharsets.UTF_8), recibido.getBytes(StandardCharsets.UTF_8));
    }
}
