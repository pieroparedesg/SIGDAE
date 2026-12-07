package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.AccionException;
import pe.edu.unmsm.sigdae.inbox.AccionesRepository;
import pe.edu.unmsm.sigdae.inbox.Detalle;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository.Alcance;
import pe.edu.unmsm.sigdae.inbox.DetectiveCarga;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.Evento;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.Solicitud;
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;

/**
 * Detalle de una denuncia (mesa y comisario) y acciones del comisario: validar, observar y asignar detective.
 * Antes de cada accion se comprueba que la denuncia sea de la comisaria del oficial de la sesion.
 */
@Controller
public class DenunciaController {

    private static final Logger log = LoggerFactory.getLogger(DenunciaController.class);
    static final String MSG_BD = "No se pudo completar la operación en este momento. No se modificó nada: intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).";
    static final int MOTIVO_MIN = 5;
    static final int MOTIVO_MAX = 300;   // status_history.remarks es VARCHAR2(300)

    private final DetalleRepository detalles;
    private final AccionesRepository acciones;
    private final SeguimientoRepository seguimiento;
    private final Etiquetas etiquetas;
    private final UiQueryRepository uiq;

    public DenunciaController(DetalleRepository detalles, AccionesRepository acciones,
                              SeguimientoRepository seguimiento, Etiquetas etiquetas, UiQueryRepository uiq) {
        this.uiq = uiq;
        this.detalles = detalles;
        this.acciones = acciones;
        this.seguimiento = seguimiento;
        this.etiquetas = etiquetas;
    }

    @GetMapping("/comisario/denuncia/{id}")
    public String ver(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        try {
            return mostrar(u, id, m, res);
        } catch (SQLException e) {
            return falloBd(u, m, res, e);
        }
    }

    /** Modal de decision de la bandeja: validar u observar, asignar detective o resolver la solicitud pendiente. */
    @GetMapping("/comisario/denuncia/{id}/decidir")
    public String decidir(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        m.addAttribute("id", id);
        try {
            Optional<Detalle> d = detalles.alcance(u.rol(), u.oficialId(), id) == Alcance.PROPIA
                    ? detalles.detalle(u.rol(), u.oficialId(), id) : Optional.empty();
            if (d.isEmpty()) {
                res.setStatus(HttpServletResponse.SC_NOT_FOUND);
                m.addAttribute("noDisponible", true);
                return "fragments/modal-comisario :: modal";
            }
            m.addAttribute("d", d.get());
            Optional<Solicitud> pendiente = seguimiento.solicitudes(u.rol(), u.oficialId(), id).stream()
                    .filter(Solicitud::pendiente).findFirst();
            if (pendiente.isPresent()) {
                m.addAttribute("modo", "SOLICITUD");
                m.addAttribute("pendiente", pendiente.get());
                if ("REFERRAL".equals(pendiente.get().tipo())) {
                    m.addAttribute("fiscalias", seguimiento.fiscalias(u.rol()));
                }
            } else if ("REGISTERED".equals(d.get().estado())) {
                m.addAttribute("modo", "REVISAR");
            } else if ("VALIDATED_BY_STATION".equals(d.get().estado())) {
                m.addAttribute("modo", "ASIGNAR");
                m.addAttribute("detectives", detalles.detectives(u.rol(), u.oficialId()));
            } else {
                m.addAttribute("modo", "NADA");
            }
        } catch (SQLException e) {
            log.warn("No se pudo abrir la decision de la denuncia {} (ORA-{})", id, String.format("%05d", e.getErrorCode()));
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            m.addAttribute("noDisponible", true);
        }
        return "fragments/modal-comisario :: modal";
    }

    @PostMapping("/comisario/denuncia/{id}/validar")
    public String validar(@PathVariable long id, @RequestParam(required = false) String volver, HttpSession s, Model m,
                          HttpServletResponse res, RedirectAttributes ra) {
        return accion(id, volver, s, m, res, ra, (u, d) -> {
            if (!"REGISTERED".equals(d.estado())) {
                throw new AccionException("Solo se puede validar una denuncia en estado «Registrada».");
            }
            acciones.validar(u.rol(), u.oficialId(), id);
            return "La denuncia N.° " + id + "-" + d.anio() + " fue validada. Ya puede asignarle un detective.";
        });
    }

    @PostMapping("/comisario/denuncia/{id}/observar")
    public String observar(@PathVariable long id, @RequestParam(defaultValue = "") String motivo,
                           @RequestParam(required = false) String volver, HttpSession s, Model m,
                           HttpServletResponse res, RedirectAttributes ra) {
        String texto = motivo.trim();
        ra.addFlashAttribute("motivoPrevio", motivo);
        return accion(id, volver, s, m, res, ra, (u, d) -> {
            if (!"REGISTERED".equals(d.estado())) {
                throw new AccionException("Solo se puede observar una denuncia en estado «Registrada».");
            }
            if (texto.length() < MOTIVO_MIN) {
                throw new AccionException("Escriba el motivo de la observación (mínimo " + MOTIVO_MIN + " caracteres).");
            }
            if (texto.length() > MOTIVO_MAX) {
                throw new AccionException("El motivo admite como máximo " + MOTIVO_MAX + " caracteres.");
            }
            acciones.observar(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("motivoPrevio");
            return "La denuncia N.° " + id + "-" + d.anio() + " quedó observada. La mesa de denuncias verá el motivo.";
        });
    }

    @PostMapping("/comisario/denuncia/{id}/asignar")
    public String asignar(@PathVariable long id, @RequestParam(defaultValue = "0") long detectiveId,
                          @RequestParam(required = false) String volver, HttpSession s,
                          Model m, HttpServletResponse res, RedirectAttributes ra) {
        return accion(id, volver, s, m, res, ra, (u, d) -> {
            if (!"VALIDATED_BY_STATION".equals(d.estado())) {
                throw new AccionException("Solo se puede asignar detective a una denuncia validada.");
            }
            Optional<DetectiveCarga> det = detalles.detectives(u.rol(), u.oficialId()).stream()
                    .filter(x -> x.id() == detectiveId).findFirst();
            if (det.isEmpty()) {
                throw new AccionException("Elija un detective de la lista de su comisaría.");
            }
            acciones.asignar(u.rol(), u.oficialId(), id, det.get());
            return det.get().nombre() + " quedó como detective principal de la denuncia N.° " + id + "-" + d.anio()
                    + ". La denuncia pasó a «En investigación».";
        });
    }

    @FunctionalInterface
    private interface Accion {
        /** Ejecuta la accion y devuelve el mensaje de exito. */
        String ejecutar(SesionUsuario u, Detalle d) throws SQLException, AccionException;
    }

    private String accion(long id, String volver, HttpSession s, Model m, HttpServletResponse res, RedirectAttributes ra, Accion a) {
        SesionUsuario u = sesion(s);
        try {
            Alcance alcance = detalles.alcance(u.rol(), u.oficialId(), id);
            if (alcance != Alcance.PROPIA) {
                return bloqueo(u, id, alcance, m, res);
            }
            Optional<Detalle> d = detalles.detalle(u.rol(), u.oficialId(), id);
            if (d.isEmpty()) {
                return bloqueo(u, id, Alcance.NO_EXISTE, m, res);
            }
            try {
                ra.addFlashAttribute("exito", a.ejecutar(u, d.get()));
            } catch (AccionException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        } catch (SQLException e) {
            log.warn("Fallo de base de datos en una accion sobre la denuncia (ORA-{})", String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", MSG_BD);
        }
        return "redirect:" + u.rol().ruta() + ("bandeja".equals(volver) ? "" : "/denuncia/" + id);
    }

    private String mostrar(SesionUsuario u, long id, Model m, HttpServletResponse res) throws SQLException {
        Alcance alcance = detalles.alcance(u.rol(), u.oficialId(), id);
        if (alcance != Alcance.PROPIA) {
            return bloqueo(u, id, alcance, m, res);
        }
        Optional<Detalle> d = detalles.detalle(u.rol(), u.oficialId(), id);
        if (d.isEmpty()) {
            return bloqueo(u, id, Alcance.NO_EXISTE, m, res);
        }
        List<Evento> cronologia = detalles.cronologia(u.rol(), u.oficialId(), id);
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("d", d.get());
        // Una denuncia corregida por la mesa deja de contar como observada (definicion del script 37).
        boolean observada = d.get().observada() && uiq.buscar(u.rol(), u.oficialId(), null, String.valueOf(id), null, 1, 10)
                .filas().stream().anyMatch(f -> f.id() == id && f.observada());
        m.addAttribute("observada", observada);
        m.addAttribute("lineaTiempo", etiquetas.lineaTiempo(cronologia));
        // Las solicitudes del detective son del comisario: la mesa no tiene permiso sobre pkg_case_followup ni las necesita.
        if (u.rol() == Rol.COMISARIO) {
            List<Solicitud> solicitudes = seguimiento.solicitudes(u.rol(), u.oficialId(), id);
            m.addAttribute("solicitudes", solicitudes);
            Optional<Solicitud> pendiente = solicitudes.stream().filter(Solicitud::pendiente).findFirst();
            if (pendiente.isPresent()) {
                m.addAttribute("pendiente", pendiente.get());
                if ("REFERRAL".equals(pendiente.get().tipo())) {
                    m.addAttribute("fiscalias", seguimiento.fiscalias(u.rol()));
                }
            }
        }
        if (observada && !cronologia.isEmpty()) {
            m.addAttribute("observacion", cronologia.get(cronologia.size() - 1));
        }
        if (u.rol() == Rol.COMISARIO && "VALIDATED_BY_STATION".equals(d.get().estado())) {
            m.addAttribute("detectives", detalles.detectives(u.rol(), u.oficialId()));
        }
        return "denuncia-detalle";
    }

    private String bloqueo(SesionUsuario u, long id, Alcance alcance, Model m, HttpServletResponse res) {
        return Bloqueo.aplicar(u, "denuncia", id, alcance, false, m, res);
    }

    private String falloBd(SesionUsuario u, Model m, HttpServletResponse res, SQLException e) {
        log.warn("No se pudo cargar el detalle de la denuncia (ORA-{})", String.format("%05d", e.getErrorCode()));
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("bloqueo", MSG_BD);
        res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        return "denuncia-detalle";
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
