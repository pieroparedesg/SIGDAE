package pe.edu.unmsm.sigdae.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Catalogo;
import pe.edu.unmsm.sigdae.auth.Rol;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.BandejaRepository;
import pe.edu.unmsm.sigdae.inbox.Caso;
import pe.edu.unmsm.sigdae.inbox.Denuncia;
import pe.edu.unmsm.sigdae.inbox.DetalleRepository;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.InicioRepository;
import pe.edu.unmsm.sigdae.inbox.RegistroRepository;
import pe.edu.unmsm.sigdae.inbox.SectorRef;
import pe.edu.unmsm.sigdae.inbox.SeguimientoRepository;
import pe.edu.unmsm.sigdae.inbox.SolicitudPendiente;
import pe.edu.unmsm.sigdae.mapa.FiltroMapa;
import pe.edu.unmsm.sigdae.mapa.MapaRepository;
import pe.edu.unmsm.sigdae.mapa.Resultados.Conteo;

/**
 * Pantalla de inicio de cada rol. Solo lectura: arma los datos con consultas y paquetes que ya usan las demás
 * pantallas. Lo que el servidor no tiene (prioridad, libro de ocurrencias, agenda, tendencias) no se muestra.
 */
@Controller
public class InicioController {

    private static final Logger log = LoggerFactory.getLogger(InicioController.class);
    static final String MSG_BD = "No se pudieron cargar algunos datos en este momento. Intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).";
    private static final int ATENCION = 5;
    private static final int TAMANO = 25;

    /** Un trozo del resumen del día: el texto en negrita es el dato. */
    public record Trozo(String texto, boolean dato) { }

    public record Accion(String texto, String href, String icono, boolean primaria) { }

    /** Un indicador de la franja: {@code nota} es una frase corta bajo la cifra, o nula. */
    public record Kpi(String titulo, String valor, String sufijo, String nota, String href) { }

    /** Cifra principal de la portada con su comparación, solo cuando los datos permiten calcularla. */
    public record Principal(String titulo, String valor, String nota, String href, String icono) { }

    /** Una fila de «Requieren su atención» o de expedientes. */
    public record Fila(long id, String anio, String modalidad, String modIcono, String lugar, String hace, String estado,
                       String estadoColor, String estadoIcono, boolean observada, String nota, String boton, String href,
                       boolean primario) { }

    public record Punto(String nombre, double lat, double lon, long total) { }

    public record CatalogoResumen(String titulo, int valores, String href) { }

    private final BandejaRepository bandeja;
    private final SeguimientoRepository seguimiento;
    private final DetalleRepository detalles;
    private final RegistroRepository registro;
    private final InicioRepository inicio;
    private final MapaRepository mapa;
    private final AdminRepository admin;
    private final Etiquetas etiquetas;
    private final Relativo relativo;
    private final ObjectMapper json;

    public InicioController(BandejaRepository bandeja, SeguimientoRepository seguimiento, DetalleRepository detalles,
                            RegistroRepository registro, InicioRepository inicio, MapaRepository mapa,
                            AdminRepository admin, Etiquetas etiquetas, Relativo relativo, ObjectMapper json) {
        this.bandeja = bandeja;
        this.seguimiento = seguimiento;
        this.detalles = detalles;
        this.registro = registro;
        this.inicio = inicio;
        this.mapa = mapa;
        this.admin = admin;
        this.etiquetas = etiquetas;
        this.relativo = relativo;
        this.json = json;
    }

    @GetMapping({"/mesa/inicio", "/comisario/inicio", "/detective/inicio", "/analista/inicio", "/admin/inicio"})
    public String inicio(HttpSession s, Model m) {
        SesionUsuario u = (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
        m.addAttribute("u", u);
        m.addAttribute("activo", "inicio");
        m.addAttribute("rol", u.rol().name());
        m.addAttribute("fecha", relativo.fechaLarga());
        m.addAttribute("saludo", relativo.saludo());
        List<Trozo> resumen = new ArrayList<>();
        List<Accion> acciones = new ArrayList<>();
        List<Kpi> kpis = new ArrayList<>();
        m.addAttribute("resumen", resumen);
        m.addAttribute("acciones", acciones);
        m.addAttribute("kpis", kpis);
        try {
            switch (u.rol()) {
                case MESA -> mesa(u, m, resumen, acciones, kpis);
                case COMISARIO -> comisario(u, m, resumen, acciones, kpis);
                case DETECTIVE -> detective(u, m, resumen, acciones, kpis);
                case ANALISTA -> analista(m, resumen, acciones, kpis);
                case ADMIN -> admin(m, resumen, acciones, kpis);
                default -> { }
            }
        } catch (SQLException e) {
            // Solo el codigo ORA y el rol: nunca el mensaje completo ni datos de conexion.
            log.warn("No se pudo armar el inicio del rol {} (ORA-{})", u.rol(), String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", MSG_BD);
        }
        return "inicio";
    }

    // ---- Mesa de denuncias -----------------------------------------------------------------------------------------
    private void mesa(SesionUsuario u, Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        Map<String, Integer> c = bandeja.conteos(u.rol(), u.oficialId());
        int obs = c.getOrDefault("OBSERVED", 0);
        int porValidar = Math.max(0, c.getOrDefault("REGISTERED", 0) - obs);
        int enTramite = c.getOrDefault("VALIDATED_BY_STATION", 0) + c.getOrDefault("UNDER_INVESTIGATION", 0)
                + c.getOrDefault("INTERVENTION_SCHEDULED", 0) + c.getOrDefault("REFERRED_TO_PROSECUTOR", 0);
        int total = c.entrySet().stream().filter(e -> !"OBSERVED".equals(e.getKey())).mapToInt(Map.Entry::getValue).sum();

        Principal hoy = registradasHoy(u);
        m.addAttribute("principal", hoy);
        resumen.add(new Trozo("Hoy se registraron ", false));
        resumen.add(new Trozo(hoy.valor() + (hoy.valor().equals("1") ? " denuncia" : " denuncias"), true));
        resumen.add(new Trozo(" en la comisaría. ", false));
        if (obs > 0) {
            resumen.add(new Trozo(obs + (obs == 1 ? " observada" : " observadas"), true));
            resumen.add(new Trozo(obs == 1 ? " espera su corrección y " : " esperan su corrección y ", false));
        } else {
            resumen.add(new Trozo("No hay observaciones pendientes y ", false));
        }
        resumen.add(new Trozo(String.valueOf(porValidar), true));
        resumen.add(new Trozo(" esperan la validación del comisario.", false));
        acciones.add(new Accion("Registrar denuncia", "/mesa/registrar", "file-plus", true));
        if (obs > 0) {
            acciones.add(new Accion("Ver observadas", "/mesa?estado=OBSERVED", "circle-alert", false));
        }
        kpis.add(new Kpi("Observadas por corregir", String.valueOf(obs), null, null, "/mesa?estado=OBSERVED"));
        kpis.add(new Kpi("Esperan validación", String.valueOf(porValidar), null, null, "/mesa?estado=REGISTERED"));
        kpis.add(new Kpi("En trámite", String.valueOf(enTramite), null, null, "/mesa"));
        kpis.add(new Kpi("Total en la comisaría", String.valueOf(total), null, null, "/mesa"));

        // Requieren su atención: primero las observadas, luego las registradas que esperan al comisario.
        List<Fila> atencion = new ArrayList<>();
        if (obs > 0) {
            for (Denuncia d : bandeja.pagina(u.rol(), u.oficialId(), "OBSERVED", 1, ATENCION).filas()) {
                atencion.add(fila(d, "/mesa", "Ver detalle", true));
            }
        }
        if (atencion.size() < ATENCION && porValidar > 0) {
            for (Denuncia d : bandeja.pagina(u.rol(), u.oficialId(), "REGISTERED", 1, ATENCION + obs).filas()) {
                if (!d.observada() && atencion.size() < ATENCION) {
                    atencion.add(fila(d, "/mesa", "Ver detalle", false));
                }
            }
        }
        m.addAttribute("atencion", atencion);
        m.addAttribute("atencionTitulo", "Requieren su atención");
        m.addAttribute("atencionNota", "Observadas primero");
        mapaComisaria(u, m);
    }

    /**
     * Registradas hoy y comparación con ayer, calculadas de las últimas 25 denuncias de la comisaría (orden más
     * reciente primero). Solo se compara con ayer si esas 25 llegan a un día anterior a ayer; si no, se muestra
     * «25 o más» y no se inventa la variación.
     */
    private Principal registradasHoy(SesionUsuario u) throws SQLException {
        var pag = bandeja.pagina(u.rol(), u.oficialId(), null, 1, TAMANO);
        LocalDate hoy = LocalDate.now(Relativo.LIMA);
        long nHoy = pag.filas().stream().filter(d -> d.registrada().toLocalDate().equals(hoy)).count();
        long nAyer = pag.filas().stream().filter(d -> d.registrada().toLocalDate().equals(hoy.minusDays(1))).count();
        boolean exacto = pag.filas().size() >= pag.total()
                || (!pag.filas().isEmpty() && pag.filas().get(pag.filas().size() - 1).registrada().toLocalDate().isBefore(hoy.minusDays(1)));
        if (!exacto) {
            return new Principal("Registradas hoy", nHoy + "+", "Hay más de " + TAMANO + " recientes; sin comparación con ayer", "/mesa", "file-plus");
        }
        long dif = nHoy - nAyer;
        String nota = dif == 0 ? "igual que ayer (" + nAyer + ")" : (dif > 0 ? "+" : "−") + Math.abs(dif) + " frente a ayer (" + nAyer + ")";
        return new Principal("Registradas hoy", String.valueOf(nHoy), nota, "/mesa", "file-plus");
    }

    // ---- Comisario -------------------------------------------------------------------------------------------------
    private void comisario(SesionUsuario u, Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        Map<String, Integer> c = bandeja.conteos(u.rol(), u.oficialId());
        int obs = c.getOrDefault("OBSERVED", 0);
        int porValidar = Math.max(0, c.getOrDefault("REGISTERED", 0) - obs);
        int sinDetective = c.getOrDefault("VALIDATED_BY_STATION", 0);
        int activas = c.getOrDefault("UNDER_INVESTIGATION", 0) + c.getOrDefault("INTERVENTION_SCHEDULED", 0);
        List<SolicitudPendiente> pendientes = seguimiento.pendientes(u.rol(), u.oficialId());

        // La más antigua por validar: última página de «Registrada» (más reciente primero), sin las observadas.
        List<Fila> porValidarFilas = new ArrayList<>();
        String masAntigua = null;
        if (porValidar > 0) {
            var primera = bandeja.pagina(u.rol(), u.oficialId(), "REGISTERED", 1, TAMANO);
            var ultima = primera.paginas() > 1 ? bandeja.pagina(u.rol(), u.oficialId(), "REGISTERED", primera.paginas(), TAMANO) : primera;
            List<Denuncia> viejas = new ArrayList<>(ultima.filas().stream().filter(d -> !d.observada()).toList());
            viejas.sort(Comparator.comparing(Denuncia::registrada));
            if (!viejas.isEmpty()) {
                masAntigua = relativo.hace(viejas.get(0).registrada()).replaceFirst("^hace ", "");
                for (Denuncia d : viejas.subList(0, Math.min(3, viejas.size()))) {
                    porValidarFilas.add(fila(d, "/comisario", "Revisar y validar", true));
                }
            }
        }
        resumen.add(new Trozo("Tiene ", false));
        resumen.add(new Trozo(porValidar + (porValidar == 1 ? " denuncia por validar" : " denuncias por validar"), true));
        resumen.add(new Trozo(masAntigua != null ? " (la más antigua espera " + masAntigua + "), " : ", ", false));
        resumen.add(new Trozo(sinDetective + " sin detective", true));
        resumen.add(new Trozo(" y ", false));
        resumen.add(new Trozo(pendientes.size() + (pendientes.size() == 1 ? " solicitud" : " solicitudes"), true));
        resumen.add(new Trozo(" del detective.", false));
        acciones.add(new Accion("Atender pendientes", "/comisario?estado=REGISTERED", "inbox", true));
        acciones.add(new Accion("Ver bandeja", "/comisario", "list", false));
        m.addAttribute("principal", new Principal("Por validar", String.valueOf(porValidar),
                masAntigua != null ? "La más antigua espera " + masAntigua : null, "/comisario?estado=REGISTERED", "badge-check"));
        kpis.add(new Kpi("Sin detective", String.valueOf(sinDetective), null, null, "/comisario?estado=VALIDATED_BY_STATION"));
        kpis.add(new Kpi("Solicitudes del detective", String.valueOf(pendientes.size()), null, null, "/comisario"));
        kpis.add(new Kpi("Activas en la comisaría", String.valueOf(activas), null, null, "/comisario?estado=UNDER_INVESTIGATION"));

        // Requieren su atención: solicitudes del detective, sin detective y por validar (las que más esperan).
        List<Fila> atencion = new ArrayList<>();
        for (SolicitudPendiente p : pendientes) {
            if (atencion.size() >= ATENCION) break;
            var mo = etiquetas.modalidad(p.modalidad());
            var es = etiquetas.estado(p.estadoCaso());
            atencion.add(new Fila(p.denunciaId(), "", mo.texto(), mo.icono(), p.sector(), relativo.hace(p.solicitada()),
                    es.texto(), es.color(), es.icono(), false,
                    ("ARCHIVE".equals(p.tipo()) ? "Solicitud de archivo" : "Solicitud de derivación") + " · " + p.solicitante(),
                    "Resolver solicitud", "/comisario/denuncia/" + p.denunciaId(), true));
        }
        if (atencion.size() < ATENCION && sinDetective > 0) {
            for (Denuncia d : bandeja.pagina(u.rol(), u.oficialId(), "VALIDATED_BY_STATION", 1, ATENCION).filas()) {
                if (atencion.size() < ATENCION) atencion.add(fila(d, "/comisario", "Asignar detective", true));
            }
        }
        for (Fila f : porValidarFilas) {
            if (atencion.size() < ATENCION) atencion.add(f);
        }
        m.addAttribute("atencion", atencion);
        m.addAttribute("atencionTitulo", "Requieren su atención");
        m.addAttribute("atencionNota", "Solicitudes primero, luego las que más esperan");

        // Derivadas a fiscalía (las 3 más recientes) y cuadro de detectives.
        List<Fila> fiscalia = new ArrayList<>();
        for (Denuncia d : bandeja.pagina(u.rol(), u.oficialId(), "REFERRED_TO_PROSECUTOR", 1, 3).filas()) {
            fiscalia.add(fila(d, "/comisario", "Ver detalle", false));
        }
        m.addAttribute("fiscalia", fiscalia);
        m.addAttribute("fiscaliaTotal", c.getOrDefault("REFERRED_TO_PROSECUTOR", 0));
        // Los más cargados primero; con muchos detectives se muestran 8 y se indica el total.
        var todos = new ArrayList<>(detalles.detectives(u.rol(), u.oficialId()));
        todos.sort(Comparator.comparingInt(pe.edu.unmsm.sigdae.inbox.DetectiveCarga::activos).reversed());
        m.addAttribute("detectivesTotal", todos.size());
        m.addAttribute("detectives", todos.subList(0, Math.min(8, todos.size())));
        mapaComisaria(u, m);
    }

    // ---- Detective -------------------------------------------------------------------------------------------------
    private void detective(SesionUsuario u, Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        var carga = seguimiento.carga(u.rol(), u.oficialId());
        Map<String, Integer> c = seguimiento.conteos(u.rol(), u.oficialId());
        List<Caso> casos = new ArrayList<>(seguimiento.misCasos(u.rol(), u.oficialId(), "ACTIVE", 1, TAMANO).filas());
        casos.sort(Comparator.comparing(Caso::asignado, Comparator.nullsLast(Comparator.naturalOrder())));
        int programadas = c.getOrDefault("INTERVENTION_SCHEDULED", 0);
        int enInvestigacion = c.getOrDefault("UNDER_INVESTIGATION", 0);
        long conSolicitud = casos.stream().filter(k -> k.solicitudPendiente() != null).count();

        resumen.add(new Trozo("Lleva ", false));
        resumen.add(new Trozo(carga.activos() + " de " + carga.limite() + " casos activos", true));
        if (programadas > 0) {
            resumen.add(new Trozo(" y tiene ", false));
            resumen.add(new Trozo(programadas + (programadas == 1 ? " intervención programada" : " intervenciones programadas"), true));
        }
        resumen.add(new Trozo(". ", false));
        if (conSolicitud > 0) {
            resumen.add(new Trozo("Espera la respuesta del comisario a " + conSolicitud + (conSolicitud == 1 ? " solicitud." : " solicitudes."), false));
        }
        acciones.add(new Accion("Ver mis casos", "/detective", "folder-open", true));
        int libres = Math.max(0, carga.limite() - carga.activos());
        m.addAttribute("carga", carga);
        m.addAttribute("principal", new Principal("Casos activos", carga.activos() + "/" + carga.limite(),
                libres == 0 ? "Sin cupo: no puede recibir más casos" : libres + (libres == 1 ? " cupo libre" : " cupos libres"), "/detective", "folder-open"));
        kpis.add(new Kpi("En investigación", String.valueOf(enInvestigacion), null, null, "/detective?estado=UNDER_INVESTIGATION"));
        kpis.add(new Kpi("Intervención programada", String.valueOf(programadas), null, null, "/detective?estado=INTERVENTION_SCHEDULED"));
        kpis.add(new Kpi("Solicitudes pendientes", String.valueOf(conSolicitud), null, "Esperan al comisario", "/detective"));

        List<Fila> filas = new ArrayList<>();
        for (Caso k : casos.subList(0, Math.min(casos.size(), 6))) {
            var mo = etiquetas.modalidad(k.modalidad());
            var es = etiquetas.estado(k.estado());
            filas.add(new Fila(k.id(), String.valueOf(k.anio()), mo.texto(), mo.icono(), k.direccion(),
                    k.asignado() == null ? "" : "asignado " + relativo.hace(k.asignado()), es.texto(), es.color(), es.icono(), false,
                    k.solicitudPendiente() != null ? "Solicitud pendiente del comisario" : null,
                    "Abrir caso", "/detective/denuncia/" + k.id(), k.solicitudPendiente() == null));
        }
        m.addAttribute("atencion", filas);
        m.addAttribute("atencionTitulo", "Expedientes a su cargo");
        m.addAttribute("atencionNota", "Asignados hace más tiempo primero");
    }

    // ---- Analista ---------------------------------------------------------------------------------------------------
    private void analista(Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        FiltroMapa todo = new FiltroMapa(null, null, null, null, null);
        Object[] t = mapa.totales(todo);
        long total = (Long) t[0];
        Map<Long, Long> porSector = mapa.conteosPorSector(todo);
        List<Conteo> mods = new ArrayList<>(mapa.porModalidad(todo).stream()
                .map(x -> new Conteo(x.id(), x.codigo(), etiquetas.modalidad(x.codigo()).texto(), x.total())).toList());
        List<Conteo> ests = new ArrayList<>(mapa.porEstado(todo).stream()
                .map(x -> new Conteo(x.id(), x.codigo(), etiquetas.estado(x.codigo()).texto(), x.total())).toList());
        mods.sort(Comparator.comparingLong(Conteo::total).reversed());
        long maxSector = porSector.values().stream().mapToLong(Long::longValue).max().orElse(0);
        long minSector = porSector.values().stream().mapToLong(Long::longValue).min().orElse(0);
        resumen.add(new Trozo("La base registra ", false));
        resumen.add(new Trozo(String.format("%,d denuncias", total), true));
        resumen.add(new Trozo(" en " + porSector.size() + " sectores", false));
        if (t[1] != null && t[2] != null) {
            resumen.add(new Trozo(", entre el " + ((LocalDateTime) t[1]).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + " y el " + ((LocalDateTime) t[2]).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")), false));
        }
        resumen.add(new Trozo(".", false));
        acciones.add(new Accion("Abrir mapa del delito", "/analista", "map", true));
        m.addAttribute("principal", new Principal("Denuncias registradas", String.format("%,d", total),
                "Rango por sector: " + minSector + " a " + maxSector, "/analista", "file-text"));
        if (!mods.isEmpty()) {
            Conteo p = mods.get(0);
            kpis.add(new Kpi("Modalidad principal", p.texto(), null, total == 0 ? null : Math.round(p.total() * 100.0 / total) + " % del total", "/analista"));
        }
        kpis.add(new Kpi("Sectores", String.valueOf(porSector.size()), null, null, "/analista"));
        kpis.add(new Kpi("Máximo por sector", String.valueOf(maxSector), null, "mínimo " + minSector, "/analista"));
        m.addAttribute("maxMod", Math.max(1, mods.stream().mapToLong(Conteo::total).max().orElse(1)));
        m.addAttribute("maxEst", Math.max(1, ests.stream().mapToLong(Conteo::total).max().orElse(1)));
        m.addAttribute("porModalidad", mods);
        m.addAttribute("porEstado", ests);
        m.addAttribute("totalGeneral", total);
    }

    // ---- Administrador de datos -----------------------------------------------------------------------------------
    private void admin(Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        List<CatalogoResumen> cats = new ArrayList<>();
        int valores = 0;
        for (Catalogo c : Catalogo.values()) {
            int n = admin.catalogo(c).size();
            valores += n;
            cats.add(new CatalogoResumen(c.titulo(), n, "/admin?tipo=" + c.slug()));
        }
        int oficiales = admin.oficiales(null, null, null, null, null, 1, 1).total();
        int comisarias = admin.comisarias(null, null, 1, 1).total();
        int sectores = admin.sectores(null, null, 1, 1).total();
        resumen.add(new Trozo("Los catálogos tienen ", false));
        resumen.add(new Trozo(valores + " valores", true));
        resumen.add(new Trozo(". Hay ", false));
        resumen.add(new Trozo(String.format("%,d oficiales", oficiales), true));
        resumen.add(new Trozo(", " + comisarias + " comisarías y " + sectores + " sectores.", false));
        acciones.add(new Accion("Gestionar catálogos", "/admin", "database", true));
        acciones.add(new Accion("Personal", "/admin/personal", "users", false));
        acciones.add(new Accion("Geografía", "/admin/geografia", "map-pinned", false));
        m.addAttribute("principal", new Principal("Valores en catálogos", String.valueOf(valores), "en " + cats.size() + " catálogos", "/admin", "database"));
        kpis.add(new Kpi("Oficiales", String.format("%,d", oficiales), null, null, "/admin/personal"));
        kpis.add(new Kpi("Comisarías", String.valueOf(comisarias), null, null, "/admin/geografia"));
        kpis.add(new Kpi("Sectores", String.valueOf(sectores), null, null, "/admin/geografia"));
        m.addAttribute("catalogos", cats);
    }

    // ---- piezas comunes ---------------------------------------------------------------------------------------------
    private Fila fila(Denuncia d, String base, String boton, boolean primario) {
        var mo = etiquetas.modalidad(d.modalidad());
        var es = etiquetas.estado(d.estado());
        return new Fila(d.id(), String.valueOf(d.anio()), mo.texto(), mo.icono(), d.direccion(), relativo.hace(d.registrada()),
                es.texto(), es.color(), es.icono(), d.observada(), null, boton, base + "/denuncia/" + d.id(), primario);
    }

    /** Un punto por sector de la comisaría, en su punto de referencia, con el total de denuncias del sector. */
    private void mapaComisaria(SesionUsuario u, Model m) throws SQLException {
        List<Punto> puntos = new ArrayList<>();
        for (SectorRef s : registro.sectores(u.rol(), u.oficialId())) {
            if (s.latitud() == null || s.longitud() == null) continue;
            puntos.add(new Punto(s.nombre(), s.latitud().doubleValue(), s.longitud().doubleValue(),
                    inicio.denunciasDelSector(u.rol(), s.id())));
        }
        try {
            m.addAttribute("puntosJson", json.writeValueAsString(puntos));
        } catch (JsonProcessingException e) {
            m.addAttribute("puntosJson", "[]");
        }
        m.addAttribute("puntosTotal", puntos.size());
    }
}
