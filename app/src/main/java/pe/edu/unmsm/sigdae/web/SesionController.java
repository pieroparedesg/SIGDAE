package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import pe.edu.unmsm.sigdae.auth.Csrf;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;

/**
 * Apoyo del contador de sesion de la cabecera. No consulta la base. El latido es una peticion con la cookie de sesion,
 * de modo que el servidor reinicia su plazo de inactividad; {@code cerrar} la invalida cuando el contador llega a cero.
 */
@RestController
public class SesionController {

    @PostMapping("/sesion/latido")
    public ResponseEntity<Void> latido(HttpServletRequest req) {
        return validar(req, false);
    }

    @PostMapping("/sesion/cerrar")
    public ResponseEntity<Void> cerrar(HttpServletRequest req) {
        return validar(req, true);
    }

    private static ResponseEntity<Void> validar(HttpServletRequest req, boolean cerrar) {
        HttpSession s = req.getSession(false);
        if (s == null || s.getAttribute(SesionUsuario.ATRIBUTO) == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (!Csrf.valido(req)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        if (cerrar) {
            s.invalidate();
        }
        return ResponseEntity.noContent().build();
    }
}
