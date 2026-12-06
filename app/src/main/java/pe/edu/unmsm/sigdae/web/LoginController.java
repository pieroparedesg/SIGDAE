package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.unmsm.sigdae.auth.AuthService;
import pe.edu.unmsm.sigdae.auth.AutenticacionException;
import pe.edu.unmsm.sigdae.auth.Csrf;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;

@Controller
public class LoginController {

    private final AuthService auth;

    public LoginController(AuthService auth) {
        this.auth = auth;
    }

    @GetMapping("/")
    public String raiz(HttpSession s) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        return "redirect:" + (u == null ? "/login" : u.rol().inicio());
    }

    @GetMapping("/login")
    public String formulario(HttpSession s, Model m, @RequestParam(required = false) String salio,
                             @RequestParam(required = false) String sesion) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        if (u != null) {
            return "redirect:" + u.rol().inicio();
        }
        if (salio != null) {
            m.addAttribute("info", "Sesión cerrada correctamente.");
        } else if (sesion != null) {
            m.addAttribute("info", "Su sesión se cerró por inactividad. Vuelva a ingresar.");
        }
        m.addAttribute("cuentas", auth.cuentasDemo());
        return "login";
    }

    @PostMapping("/login")
    public String ingresar(@RequestParam(defaultValue = "") String usuario,
                           @RequestParam(defaultValue = "") String clave,
                           HttpServletRequest req, Model m) {
        try {
            SesionUsuario u = auth.autenticar(usuario, clave);
            req.getSession(true);
            req.changeSessionId();   // evita la fijacion de sesion
            req.getSession().setAttribute(SesionUsuario.ATRIBUTO, u);
            req.getSession().setAttribute(Csrf.ATRIBUTO, Csrf.nuevo());
            return "redirect:" + u.rol().inicio();
        } catch (AutenticacionException e) {
            m.addAttribute("error", e.getMessage());
            m.addAttribute("usuario", usuario.trim());
            m.addAttribute("cuentas", auth.cuentasDemo());
            return "login";
        }
    }

    @PostMapping("/logout")
    public String salir(HttpSession s) {
        s.invalidate();
        return "redirect:/login?salio";
    }
}
