package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;

/** Pagina del mapa del delito del analista. Los datos llegan por /analista/api. */
@Controller
public class AnalistaController {

    @GetMapping("/analista")
    public String mapa(HttpSession s, Model m) {
        m.addAttribute("u", s.getAttribute(SesionUsuario.ATRIBUTO));
        return "analista-mapa";
    }
}
