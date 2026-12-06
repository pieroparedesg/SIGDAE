package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.BandejaRepository;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.PaginaDenuncias;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;

/** Bandeja de denuncias de la comisaria, para la mesa de denuncias y para el comisario (mismas filas, segun su sesion). */
@Controller
public class BandejaController {

    private static final Logger log = LoggerFactory.getLogger(BandejaController.class);
    private static final int TAMANO = 25;

    public record Etapa(String clave, String texto, int total, boolean activa) { }

    private final BandejaRepository repo;
    private final Etiquetas etiquetas;
    private final SeguimientoRepository seguimiento;

    public BandejaController(BandejaRepository repo, Etiquetas etiquetas, SeguimientoRepository seguimiento) {
        this.repo = repo;
        this.etiquetas = etiquetas;
        this.seguimiento = seguimiento;
    }

    @GetMapping({"/mesa", "/comisario"})
    public String bandeja(HttpSession s, Model m,
                          @RequestParam(required = false) String estado,
                          @RequestParam(defaultValue = "1") int pagina) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        String filtro = (estado != null && etiquetas.esEstadoValido(estado)) ? estado : null;
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("filtro", filtro);
        m.addAttribute("filtroTexto", filtro == null ? null : etiquetas.estado(filtro).texto());
        try {
            Map<String, Integer> conteos = repo.conteos(u.rol(), u.oficialId());
            PaginaDenuncias pag = repo.pagina(u.rol(), u.oficialId(), filtro, Math.max(1, pagina), TAMANO);
            if (pag.filas().isEmpty() && pag.pagina() > 1) {
                return "redirect:" + u.rol().ruta() + (filtro == null ? "" : "?estado=" + filtro);
            }
            m.addAttribute("etapas", etapas(conteos, filtro));
            if (u.rol() == pe.edu.unmsm.sigdae.auth.Rol.COMISARIO) {
                m.addAttribute("pendientes", seguimiento.pendientes(u.rol(), u.oficialId()));
            }
            m.addAttribute("pag", pag);
        } catch (SQLException e) {
            // Solo el codigo ORA y el rol: nunca el mensaje completo ni datos de conexion.
            log.warn("No se pudo cargar la bandeja del rol {} (ORA-{})", u.rol(), String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", "No se pudieron cargar las denuncias en este momento. Intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).");
        }
        return "bandeja";
    }

    /** Una pestana por cada estado del catalogo (con su conteo, 0 incluido), mas «Todas». */
    private List<Etapa> etapas(Map<String, Integer> conteos, String filtro) {
        // «OBSERVED» es un subconjunto de REGISTERED: no entra en el total.
        int todas = conteos.entrySet().stream().filter(e -> !"OBSERVED".equals(e.getKey())).mapToInt(Map.Entry::getValue).sum();
        List<Etapa> r = new ArrayList<>();
        r.add(new Etapa("", "Todas", todas, filtro == null));
        conteos.forEach((codigo, n) -> r.add(new Etapa(codigo, etiquetas.estado(codigo).texto(), n, codigo.equals(filtro))));
        return r;
    }
}
