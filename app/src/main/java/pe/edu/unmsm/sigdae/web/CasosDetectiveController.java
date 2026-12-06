package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.AccionException;
import pe.edu.unmsm.sigdae.inbox.AccionesRepository;
import pe.edu.unmsm.sigdae.inbox.Detalle;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository.Alcance;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.PaginaCasos;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.Solicitud;

/**
 * Bandeja «Mis casos» del detective, el detalle de cada caso y sus acciones: registrar avance y solicitar el
 * archivo o la derivacion a Fiscalia (la autorizacion final es del comisario). Solo ve los casos de los que es
 * detective principal; cualquier otro recibe 403.
 */
@Controller
public class CasosDetectiveController {

    private static final Logger log = LoggerFactory.getLogger(CasosDetectiveController.class);
    private static final int TAMANO = 25;
    static final int AVANCE_MIN = 5, AVANCE_MAX = 280;
    static final int ARCHIVO_MIN = 5, ARCHIVO_MAX = 270;
    static final int INFORME_MIN = 10, INFORME_MAX = 500;

    public record Etapa(String clave, String texto, int total, boolean activa) { }

    private final SeguimientoRepository seguimiento;
    private final DetalleRepository detalles;
    private final AccionesRepository acciones;
    private final Etiquetas etiquetas;

    public CasosDetectiveController(SeguimientoRepository seguimiento, DetalleRepository detalles,
                                    AccionesRepository acciones, Etiquetas etiquetas) {
        this.seguimiento = seguimiento;
        this.detalles = detalles;
        this.acciones = acciones;
        this.etiquetas = etiquetas;
    }

    // ---- Mis casos --------------------------------------------------------------------------------------
    @GetMapping("/detective")
    public String misCasos(HttpSession s, Model m, @RequestParam(required = false) String estado,
                           @RequestParam(defaultValue = "1") int pagina) {
        SesionUsuario u = sesion(s);
        String filtro = (estado != null && (estado.equals("ACTIVE") || etiquetas.esEstadoValido(estado))) ? estado : "ACTIVE";
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("filtro", filtro);
        try {
            Map<String, Integer> conteos = seguimiento.conteos(u.rol(), u.oficialId());
            PaginaCasos pag = seguimiento.misCasos(u.rol(), u.oficialId(), filtro, Math.max(1, pagina), TAMANO);
            if (pag.filas().isEmpty() && pag.pagina() > 1) {
                return "redirect:/detective?estado=" + filtro;
            }
            m.addAttribute("etapas", etapas(conteos, filtro));
            m.addAttribute("pag", pag);
            m.addAttribute("carga", seguimiento.carga(u.rol(), u.oficialId()));
            m.addAttribute("filtroTexto", "ACTIVE".equals(filtro) ? "Activos" : etiquetas.estado(filtro).texto());
        } catch (SQLException e) {
            log.warn("No se pudo cargar «Mis casos» (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", DenunciaController.MSG_BD);
        }
        return "casos-detective";
    }

    private List<Etapa> etapas(Map<String, Integer> conteos, String filtro) {
        List<Etapa> r = new ArrayList<>();
        conteos.forEach((codigo, n) -> r.add(new Etapa(codigo,
                "ACTIVE".equals(codigo) ? "Activos" : etiquetas.estado(codigo).texto(), n, codigo.equals(filtro))));
        return r;
    }

    // ---- Detalle del caso ---------------------------------------------------------------------------------
    @GetMapping("/detective/denuncia/{id}")
    public String ver(@PathVariable long id, HttpSession s, Model m, HttpServletResponse res) {
        SesionUsuario u = sesion(s);
        try {
            return mostrar(u, id, m, res);
        } catch (SQLException e) {
            log.warn("No se pudo cargar el caso (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("u", u);
            m.addAttribute("base", u.rol().ruta());
            m.addAttribute("bloqueo", DenunciaController.MSG_BD);
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return "denuncia-detalle";
        }
    }

    private String mostrar(SesionUsuario u, long id, Model m, HttpServletResponse res) throws SQLException {
        Alcance alcance = detalles.alcanceCaso(u.rol(), u.oficialId(), id);
        Optional<Detalle> d = alcance == Alcance.PROPIA ? detalles.detalleCaso(u.rol(), u.oficialId(), id) : Optional.empty();
        if (d.isEmpty()) {
            return Bloqueo.aplicar(u, "denuncia", id, alcance == Alcance.PROPIA ? Alcance.NO_EXISTE : alcance, true, m, res);
        }
        m.addAttribute("u", u);
        m.addAttribute("base", u.rol().ruta());
        m.addAttribute("d", d.get());
        m.addAttribute("lineaTiempo", etiquetas.lineaTiempo(detalles.cronologiaCaso(u.rol(), u.oficialId(), id)));
        List<Solicitud> solicitudes = seguimiento.solicitudes(u.rol(), u.oficialId(), id);
        m.addAttribute("solicitudes", solicitudes);
        m.addAttribute("hayPendiente", solicitudes.stream().anyMatch(Solicitud::pendiente));
        return "denuncia-detalle";
    }

    // ---- Acciones del detective -----------------------------------------------------------------------------
    @PostMapping("/detective/denuncia/{id}/avance")
    public String avance(@PathVariable long id, @RequestParam(defaultValue = "") String nota, HttpSession s, Model m,
                         HttpServletResponse res, RedirectAttributes ra) {
        String texto = nota.trim();
        ra.addFlashAttribute("avancePrevio", nota);
        return accion(id, s, m, res, ra, (u, d) -> {
            validarLargo(texto, AVANCE_MIN, AVANCE_MAX, "el avance");
            acciones.registrarAvance(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("avancePrevio");
            return "El avance quedó registrado en el historial del caso " + id + "-" + d.anio() + ".";
        });
    }

    @PostMapping("/detective/denuncia/{id}/archivo")
    public String archivo(@PathVariable long id, @RequestParam(defaultValue = "") String motivo, HttpSession s, Model m,
                          HttpServletResponse res, RedirectAttributes ra) {
        String texto = motivo.trim();
        ra.addFlashAttribute("archivoPrevio", motivo);
        return accion(id, s, m, res, ra, (u, d) -> {
            if (!"UNDER_INVESTIGATION".equals(d.estado())) {
                throw new AccionException("Solo se puede pedir el archivo de un caso en investigación.");
            }
            validarLargo(texto, ARCHIVO_MIN, ARCHIVO_MAX, "el motivo del archivo");
            acciones.solicitarArchivo(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("archivoPrevio");
            return "La solicitud de archivo quedó registrada. El comisario debe autorizarla: el caso sigue en investigación.";
        });
    }

    @PostMapping("/detective/denuncia/{id}/derivacion")
    public String derivacion(@PathVariable long id, @RequestParam(defaultValue = "") String informe, HttpSession s,
                             Model m, HttpServletResponse res, RedirectAttributes ra) {
        String texto = informe.trim();
        ra.addFlashAttribute("informePrevio", informe);
        return accion(id, s, m, res, ra, (u, d) -> {
            if (!"INTERVENTION_SCHEDULED".equals(d.estado())) {
                throw new AccionException("Solo se puede pedir la derivación a Fiscalía cuando el caso tiene una intervención programada.");
            }
            validarLargo(texto, INFORME_MIN, INFORME_MAX, "el informe");
            acciones.solicitarDerivacion(u.rol(), u.oficialId(), id, texto);
            ra.getFlashAttributes().remove("informePrevio");
            return "La solicitud de derivación a Fiscalía quedó registrada. El comisario debe autorizarla y elegir la fiscalía.";
        });
    }

    private static void validarLargo(String texto, int min, int max, String que) throws AccionException {
        if (texto.length() < min) {
            throw new AccionException("Escriba " + que + " (mínimo " + min + " caracteres).");
        }
        if (texto.length() > max) {
            throw new AccionException("Escriba " + que + " con " + max + " caracteres como máximo.");
        }
    }

    @FunctionalInterface
    private interface Accion {
        String ejecutar(SesionUsuario u, Detalle d) throws SQLException, AccionException;
    }

    private String accion(long id, HttpSession s, Model m, HttpServletResponse res, RedirectAttributes ra, Accion a) {
        SesionUsuario u = sesion(s);
        try {
            Alcance alcance = detalles.alcanceCaso(u.rol(), u.oficialId(), id);
            Optional<Detalle> d = alcance == Alcance.PROPIA ? detalles.detalleCaso(u.rol(), u.oficialId(), id) : Optional.empty();
            if (d.isEmpty()) {
                return Bloqueo.aplicar(u, "denuncia", id, alcance == Alcance.PROPIA ? Alcance.NO_EXISTE : alcance, true, m, res);
            }
            try {
                ra.addFlashAttribute("exito", a.ejecutar(u, d.get()));
            } catch (AccionException e) {
                ra.addFlashAttribute("error", e.getMessage());
            }
        } catch (SQLException e) {
            log.warn("Fallo de base de datos en una accion del detective (ORA-{})", String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", DenunciaController.MSG_BD);
        }
        return "redirect:/detective/denuncia/" + id;
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
