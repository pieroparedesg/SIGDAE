package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.ui.Model;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository.Alcance;

/** Mensajes claros, en español, cuando un objeto es de otra comisaria, de otro detective o no existe. */
final class Bloqueo {

    private Bloqueo() { }

    /** Prepara el modelo de «denuncia-detalle» con el aviso y fija 403 (ajeno) o 404 (inexistente). */
    static String aplicar(SesionUsuario u, String objeto, long id, Alcance alcance, boolean esCasoDeDetective,
                          Model m, HttpServletResponse res) {
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        if (alcance == Alcance.OTRA_COMISARIA) {
            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
            m.addAttribute("bloqueo", esCasoDeDetective
                    ? "El caso N.° " + id + " no está asignado a usted como detective principal. "
                      + "Solo puede ver y trabajar los casos que tiene asignados."
                    : "La " + objeto + " N.° " + id + " pertenece a otra comisaría. Su cuenta (" + u.nombre() + ", " + u.lugar()
                      + ") solo puede consultar y actuar sobre las denuncias de su propia comisaría.");
        } else {
            res.setStatus(HttpServletResponse.SC_NOT_FOUND);
            m.addAttribute("bloqueo", "La " + objeto + " N.° " + id + " no existe.");
        }
        return "denuncia-detalle";
    }
}
