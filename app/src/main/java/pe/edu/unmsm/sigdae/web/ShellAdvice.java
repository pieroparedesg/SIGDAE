package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.BandejaRepository;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;
import java.time.LocalDateTime;

/**
 * Datos de la cabecera compartida (campana y contador de la pestaña «Denuncias»). Solo lectura:
 * reutiliza los conteos por estado y las solicitudes pendientes que ya consultan las bandejas.
 * Se aplica solo a las vistas HTML, no a las APIs JSON.
 */
@ControllerAdvice(assignableTypes = {BandejaController.class, CasosDetectiveController.class, DenunciaController.class,
        RegistroMesaController.class, AdminCatalogosController.class, AdminGeografiaController.class,
        AdminPersonalController.class, AnalistaController.class, InicioController.class, MesaController.class})
public class ShellAdvice {

    private static final Logger log = LoggerFactory.getLogger(ShellAdvice.class);

    /** Un aviso real de la campana: {@code href} es una ruta de la aplicacion. */
    public record Aviso(String icono, String titulo, String detalle, String href, LocalDateTime fecha) { }

    /** Franja bajo la cabecera: el mismo dato de la campana, en una frase con una accion. */
    public record Franja(String texto, String boton, String href) { }

    public record Shell(List<Aviso> avisos, int contador, Franja franja) {
        static final Shell VACIO = new Shell(List.of(), 0, null);
    }

    private final BandejaRepository bandeja;
    private final SeguimientoRepository seguimiento;
    private final UiQueryRepository uiq;

    public ShellAdvice(BandejaRepository bandeja, SeguimientoRepository seguimiento, UiQueryRepository uiq) {
        this.bandeja = bandeja;
        this.seguimiento = seguimiento;
        this.uiq = uiq;
    }

    @ModelAttribute("shell")
    public Shell shell(HttpSession s, HttpServletRequest req) {
        String uri = req.getRequestURI();
        if (uri.endsWith("/cajon") || uri.endsWith("/corregir") || uri.endsWith("/decidir")) {
            return Shell.VACIO;   // fragmentos pedidos por fetch: no llevan cabecera
        }
        if (!"GET".equals(req.getMethod())) {
            return Shell.VACIO;   // los POST redirigen: no se gasta una consulta
        }
        SesionUsuario u = s == null ? null : (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        if (u == null || u.oficialId() == null) {
            return Shell.VACIO;
        }
        try {
            List<Aviso> avisos = new ArrayList<>();
            int contador = 0;
            Franja franja = null;
            switch (u.rol()) {
                case MESA -> {
                    // «Observada» sigue la definicion del script 37 (una correccion deja de contarla).
                    int obs = uiq.conteos(u.rol(), u.oficialId()).getOrDefault("OBSERVED", 0);
                    for (UiQueryRepository.AvisoBd a : uiq.avisos(u.rol(), u.oficialId())) {
                        avisos.add(new Aviso("circle-alert", "El comisario observó la denuncia " + a.denunciaId(),
                                null, "/mesa?estado=OBSERVED&ver=" + a.denunciaId(), a.fecha()));
                    }
                    contador = obs;
                    if (obs > 0) {
                        franja = new Franja("El comisario observó " + plural(obs, "denuncia", "denuncias")
                                + ". Corríjalas para que continúe su trámite.", "Ver observadas", "/mesa?estado=OBSERVED");
                    }
                }
                case COMISARIO -> {
                    Map<String, Integer> c = uiq.conteos(u.rol(), u.oficialId());
                    // WAITING_VALIDATION = REGISTERED sin observar (las observadas esperan a la mesa).
                    int porValidar = c.getOrDefault("WAITING_VALIDATION", 0);
                    int sinDetective = c.getOrDefault("VALIDATED_BY_STATION", 0);
                    int solicitudes = seguimiento.pendientes(u.rol(), u.oficialId()).size();
                    if (porValidar > 0) {
                        avisos.add(new Aviso("inbox", plural(porValidar, "denuncia por validar", "denuncias por validar"),
                                "Esperan su decisión", "/comisario?estado=WAITING_VALIDATION", null));
                    }
                    if (sinDetective > 0) {
                        avisos.add(new Aviso("user-round-search", plural(sinDetective, "denuncia sin detective", "denuncias sin detective"),
                                "Validadas, falta asignar", "/comisario?estado=VALIDATED_BY_STATION", null));
                    }
                    if (solicitudes > 0) {
                        avisos.add(new Aviso("gavel", plural(solicitudes, "solicitud del detective", "solicitudes del detective"),
                                "Esperan su decisión", "/comisario?estado=HAS_REQUEST", null));
                    }
                    contador = porValidar + sinDetective + solicitudes;
                    // La franja solo aparece cuando un detective espera respuesta; lo demás ya está en la campana.
                    if (solicitudes > 0) {
                        franja = new Franja("Requiere su atención: " + porValidar + " por validar, " + sinDetective
                                + " sin detective y " + solicitudes + (solicitudes == 1 ? " solicitud" : " solicitudes")
                                + " del detective por resolver.", "Ver pendientes", "/comisario");
                    }
                }
                default -> { }
            }
            return new Shell(List.copyOf(avisos), contador, franja);
        } catch (SQLException e) {
            // Solo el codigo ORA y el rol; la cabecera sigue funcionando sin avisos.
            log.warn("No se pudieron calcular los avisos de la cabecera del rol {} (ORA-{})", u.rol(), String.format("%05d", e.getErrorCode()));
            return Shell.VACIO;
        }
    }

    private static String plural(int n, String uno, String varios) {
        return n + " " + (n == 1 ? uno : varios);
    }
}
