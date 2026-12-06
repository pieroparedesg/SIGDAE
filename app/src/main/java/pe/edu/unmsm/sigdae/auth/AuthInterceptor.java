package pe.edu.unmsm.sigdae.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Protege las rutas de cada rol: sin sesion va al login; con sesion de otro rol recibe 403.
 * Se registra solo sobre las rutas de rol y la raiz.
 */
public class AuthInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        HttpSession s = req.getSession(false);
        SesionUsuario u = s == null ? null : (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        if (u == null) {
            res.sendRedirect(req.getContextPath() + "/login");
            return false;
        }
        // Toda accion que modifica (POST) exige el token de la sesion.
        if ("POST".equals(req.getMethod()) && !Csrf.valido(req)) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }
        String ruta = req.getRequestURI().substring(req.getContextPath().length());
        if (ruta.equals("/") || ruta.isEmpty() || ruta.equals("/logout")) {
            return true;
        }
        for (Rol r : Rol.values()) {
            if (ruta.equals(r.ruta()) || ruta.startsWith(r.ruta() + "/")) {
                if (r != u.rol()) {
                    res.sendError(HttpServletResponse.SC_FORBIDDEN);
                    return false;
                }
                return true;
            }
        }
        return true;
    }
}
