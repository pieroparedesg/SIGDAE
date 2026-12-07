package pe.edu.unmsm.sigdae.web;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Pone {@code assets} en el modelo de todas las vistas para versionar los CSS y JS ({@code ${assets.url('/css/sigdae.css')}}). */
@ControllerAdvice(annotations = org.springframework.stereotype.Controller.class)
public class AssetsAdvice {

    private final Assets assets;

    public AssetsAdvice(Assets assets) {
        this.assets = assets;
    }

    /** Segundos de inactividad que concede el servidor a esta sesion (el contador de la cabecera usa este valor). */
    @ModelAttribute("sesionSeg")
    public int sesionSegundos(jakarta.servlet.http.HttpServletRequest req) {
        jakarta.servlet.http.HttpSession s = req.getSession(false);
        return s == null ? 0 : s.getMaxInactiveInterval();
    }

    @ModelAttribute("assets")
    public Assets assets() {
        return assets;
    }
}
