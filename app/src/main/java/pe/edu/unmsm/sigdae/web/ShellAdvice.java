package pe.edu.unmsm.sigdae.web;

import pe.edu.unmsm.sigdae.inbox.IntervencionRepository;
import pe.edu.unmsm.sigdae.inbox.Intervencion;
import java.util.Optional;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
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

    public record Shell(List<Aviso> avisos, int contador, Franja franja, boolean intervenciones) {
        static final Shell VACIO = new Shell(List.of(), 0, null, false);
    }

    private final PanelAdmin panelAdmin;
    private final BandejaRepository bandeja;
    private final SeguimientoRepository seguimiento;
    private final UiQueryRepository uiq;
    private final ColaComisario colaComisario;
    private final IntervencionRepository intervencionRepo;

    public ShellAdvice(BandejaRepository bandeja, SeguimientoRepository seguimiento, UiQueryRepository uiq,
                       ColaComisario colaComisario, IntervencionRepository intervencionRepo, PanelAdmin panelAdmin) {
        this.panelAdmin = panelAdmin;
        this.intervencionRepo = intervencionRepo;
        this.colaComisario = colaComisario;
        this.bandeja = bandeja;
        this.seguimiento = seguimiento;
        this.uiq = uiq;
    }

    @ModelAttribute("shell")
    public Shell shell(HttpSession s, HttpServletRequest req) {
        String uri = req.getRequestURI();
        if (uri.endsWith("/cajon") || uri.endsWith("/corregir") || uri.endsWith("/decidir") || uri.contains("/accion/")) {
            return Shell.VACIO;   // fragmentos pedidos por fetch: no llevan cabecera
        }
        if (!"GET".equals(req.getMethod())) {
            return Shell.VACIO;   // los POST redirigen: no se gasta una consulta
        }
        SesionUsuario u = s == null ? null : (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        if (u != null && u.rol() == pe.edu.unmsm.sigdae.auth.Rol.ADMIN) {
            return administrador();
        }
        if (u == null || u.oficialId() == null) {
            return Shell.VACIO;
        }
        try {
            List<Aviso> avisos = new ArrayList<>();
            int contador = 0;
            Franja franja = null;
            boolean hayIntervenciones = false;
            switch (u.rol()) {
                case MESA -> {
                    // «Observada» sigue la definicion del script 37 (una correccion deja de contarla).
                    int obs = uiq.conteos(u.rol(), u.oficialId()).getOrDefault("OBSERVED", 0);
                    for (UiQueryRepository.AvisoBd a : uiq.avisos(u.rol(), u.oficialId())) {
                        avisos.add(new Aviso("circle-alert", "El comisario observó la denuncia " + a.denunciaId(),
                                null, "/mesa?estado=OBSERVED&q=" + a.denunciaId(), a.fecha()));
                    }
                    contador = obs;
                    if (obs > 0) {
                        franja = new Franja("El comisario observó " + plural(obs, "denuncia", "denuncias")
                                + ". Corríjalas para que continúe su trámite.", "Ver observadas", "/mesa?estado=OBSERVED");
                    }
                }
                case COMISARIO -> {
                    // Sin franja: los pendientes viven en la campana. Con cero no se agrega nada.
                    List<UiQueryRepository.Fila> cola = colaComisario.todas(u, "PENDING_ACTION");
                    int solicitudes = seguimiento.pendientes(u.rol(), u.oficialId()).size();
                    if (solicitudes > 0) {
                        avisos.add(new Aviso("gavel", plural(solicitudes, "solicitud del detective por resolver",
                                "solicitudes del detective por resolver"), "Esperan su decisión", "/comisario?estado=HAS_REQUEST", null));
                    }
                    porDenuncia(avisos, ColaComisario.sinDetective(cola), 3, "user-round-search", " sigue sin detective",
                            "denuncia más sigue sin detective", "denuncias más siguen sin detective", "/comisario?estado=VALIDATED_BY_STATION");
                    porDenuncia(avisos, ColaComisario.porValidar(cola).stream().filter(ColaComisario::masDe24h).toList(), 5,
                            "clock-alert", " lleva más de 24 h sin validar", "denuncia más lleva más de 24 h sin validar",
                            "denuncias más llevan más de 24 h sin validar", "/comisario?estado=WAITING_VALIDATION");
                    contador = cola.size();
                }
                case DETECTIVE -> {
                    // Sin el paquete de lectura (script 45) no hay enlace ni avisos de intervenciones.
                    Optional<List<Intervencion>> mias = intervencionRepo.mias(u.rol(), u.oficialId());
                    hayIntervenciones = mias.isPresent();
                    for (Intervencion i : Intervencion.deManana(mias.orElse(List.of()), LocalDate.now(Relativo.LIMA))) {
                        avisos.add(new Aviso("calendar-clock", i.tipoTexto() + " mañana a las "
                                + i.fecha().format(DateTimeFormatter.ofPattern("HH:mm")), "Denuncia " + i.denunciaId() + " · " + i.sector(),
                                "/detective/intervenciones", null));
                    }
                }
                default -> { }
            }
            return new Shell(List.copyOf(avisos), contador, franja, hayIntervenciones);
        } catch (SQLException e) {
            // Solo el codigo ORA y el rol; la cabecera sigue funcionando sin avisos.
            log.warn("No se pudieron calcular los avisos de la cabecera del rol {} (ORA-{})", u.rol(), String.format("%05d", e.getErrorCode()));
            return Shell.VACIO;
        }
    }

    /** Campana del administrador: datos que conviene revisar. Sin franja. */
    private Shell administrador() {
        try {
            PanelAdmin.Panel p = panelAdmin.datos();
            List<Aviso> avisos = new ArrayList<>();
            if (!p.sinComandante().isEmpty()) {
                avisos.add(new Aviso("shield-alert", plural(p.sinComandante().size(), "comisaría sin comandante activo",
                        "comisarías sin comandante activo"), "Ver la lista", "/admin/geografia?ver=sin-comandante", null));
            }
            if (!p.sinOficiales().isEmpty()) {
                avisos.add(new Aviso("users", plural(p.sinOficiales().size(), "comisaría sin oficiales",
                        "comisarías sin oficiales"), "Ver la lista", "/admin/geografia?ver=sin-oficiales", null));
            }
            if (!p.sinSectores().isEmpty()) {
                avisos.add(new Aviso("map-pin", plural(p.sinSectores().size(), "comisaría sin sectores",
                        "comisarías sin sectores"), "Ver la lista", "/admin/geografia?ver=sin-sectores", null));
            }
            if (!p.inactivosConCasos().isEmpty()) {
                avisos.add(new Aviso("user-x", plural(p.inactivosConCasos().size(), "oficial inactivo con casos activos",
                        "oficiales inactivos con casos activos"), "Ver los inactivos", "/admin/personal?ver=inactivos-con-casos", null));
            }
            if (p.repetidos() > 0) {
                avisos.add(new Aviso("users", String.format(java.util.Locale.US, "%,d", p.repetidos()).replace(',', '.')
                        + " oficiales con nombre repetido en su comisaría", "Ver la lista", "/admin/personal?ver=repetidos", null));
            }
            return new Shell(List.copyOf(avisos), 0, null, false);
        } catch (SQLException e) {
            log.warn("No se pudieron calcular los avisos de la cabecera del rol ADMIN (ORA-{})", String.format("%05d", e.getErrorCode()));
            return Shell.VACIO;
        }
    }

    /** Un aviso por denuncia (las que más esperan) y, si hay más, uno que resume el resto y abre la vista filtrada. */
    private static void porDenuncia(List<Aviso> avisos, List<UiQueryRepository.Fila> filas, int maximo, String icono,
                                    String frase, String restoUno, String restoVarios, String vista) {
        for (UiQueryRepository.Fila f : filas.subList(0, Math.min(maximo, filas.size()))) {
            avisos.add(new Aviso(icono, "La denuncia " + f.id() + frase, null, "/comisario/denuncia/" + f.id(), f.enEstadoDesde()));
        }
        if (filas.size() > maximo) {
            avisos.add(new Aviso(icono, plural(filas.size() - maximo, restoUno, restoVarios), "Ver la lista", vista, null));
        }
    }

    private static String plural(int n, String uno, String varios) {
        return n + " " + (n == 1 ? uno : varios);
    }
}
