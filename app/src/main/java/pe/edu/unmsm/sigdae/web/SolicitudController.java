package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.AccionException;
import pe.edu.unmsm.sigdae.inbox.AccionesRepository;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository.Alcance;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;

/**
 * Decision del comisario sobre las solicitudes del detective: aprobar o rechazar, una transaccion por accion.
 * La autorizacion final es del comisario (Entregable 1); el detective solo solicita.
 */
@Controller
public class SolicitudController {

    private static final Logger log = LoggerFactory.getLogger(SolicitudController.class);
    static final int MOTIVO_MIN = 5;
    static final int MOTIVO_MAX = 250;   // reject_request admite hasta 250 caracteres

    private final SeguimientoRepository seguimiento;
    private final AccionesRepository acciones;

    public SolicitudController(SeguimientoRepository seguimiento, AccionesRepository acciones) {
        this.seguimiento = seguimiento;
        this.acciones = acciones;
    }

    @PostMapping("/comisario/solicitud/{id}/aprobar")
    public String aprobar(@PathVariable long id, @RequestParam(defaultValue = "0") long denunciaId,
                          @RequestParam(required = false) Long fiscaliaId,
                          @RequestParam(required = false) String volver, HttpSession s, Model m,
                          HttpServletResponse res, RedirectAttributes ra) {
        return decidir(id, "bandeja".equals(volver) ? 0 : denunciaId, s, m, res, ra, u -> {
            acciones.aprobar(u.rol(), u.oficialId(), id, fiscaliaId);
            return fiscaliaId == null
                    ? "La solicitud N.° " + id + " fue aprobada: la denuncia quedó archivada."
                    : "La solicitud N.° " + id + " fue aprobada: la denuncia quedó derivada a la Fiscalía.";
        });
    }

    @PostMapping("/comisario/solicitud/{id}/rechazar")
    public String rechazar(@PathVariable long id, @RequestParam(defaultValue = "0") long denunciaId,
                           @RequestParam(defaultValue = "") String motivo,
                           @RequestParam(required = false) String volver, HttpSession s, Model m,
                           HttpServletResponse res, RedirectAttributes ra) {
        String texto = motivo.trim();
        ra.addFlashAttribute("motivoRechazoPrevio", motivo);
        return decidir(id, "bandeja".equals(volver) ? 0 : denunciaId, s, m, res, ra, u -> {
            if (texto.length() < MOTIVO_MIN) {
                throw new AccionException("Escriba el motivo del rechazo (mínimo " + MOTIVO_MIN + " caracteres).");
            }
            if (texto.length() > MOTIVO_MAX) {
                throw new AccionException("El motivo del rechazo admite como máximo " + MOTIVO_MAX + " caracteres.");
            }
            acciones.rechazar(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("motivoRechazoPrevio");
            return "La solicitud N.° " + id + " fue rechazada. El detective verá el motivo en el historial del caso.";
        });
    }

    @FunctionalInterface
    private interface Decision {
        String ejecutar(SesionUsuario u) throws SQLException, AccionException;
    }

    private String decidir(long id, long denunciaId, HttpSession s, Model m, HttpServletResponse res,
                           RedirectAttributes ra, Decision d) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        try {
            Alcance alcance = seguimiento.alcanceSolicitud(u.rol(), u.oficialId(), id);
            if (alcance != Alcance.PROPIA) {
                return Bloqueo.aplicar(u, "solicitud", id, alcance, false, m, res);
            }
            try {
                ra.addFlashAttribute("exito", d.ejecutar(u));
            } catch (AccionException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        } catch (SQLException e) {
            log.warn("Fallo de base de datos al decidir una solicitud (ORA-{})", String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", DenunciaController.MSG_BD);
        }
        return denunciaId > 0 ? "redirect:/comisario/denuncia/" + denunciaId : "redirect:/comisario";
    }
}
