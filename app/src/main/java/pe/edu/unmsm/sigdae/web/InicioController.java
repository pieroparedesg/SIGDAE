package pe.edu.unmsm.sigdae.web;

import pe.edu.unmsm.sigdae.inbox.IntervencionRepository;
import pe.edu.unmsm.sigdae.inbox.Intervencion;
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
import pe.edu.unmsm.sigdae.inbox.UiQueryRepository;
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
    private static final int DERIVACIONES = 3;
    private static final int EXPEDIENTES = 6;
    private static final int TAMANO = 25;

    /** Un trozo del resumen del día: el texto en negrita es el dato. */
    public record Trozo(String texto, boolean dato) { }

    public record Accion(String texto, String href, String icono, boolean primaria) { }

    /** Un indicador de la franja: {@code nota} es una frase corta bajo la cifra, o nula. */
    public record Kpi(String titulo, String valor, String sufijo, String nota, String href, Delta delta) {
        public Kpi(String titulo, String valor, String sufijo, String nota, String href) {
            this(titulo, valor, sufijo, nota, href, null);
        }

        /** Clave para el icono y el tono: la etapa del enlace o, si no la tiene, lo que cuenta el indicador. */
        public String clave() {
            int i = href.indexOf("estado=");
            if (i >= 0 && !href.startsWith("/admin")) return href.substring(i + 7);
            if (titulo.startsWith("Solicitudes")) return "HAS_REQUEST";
            return switch (titulo) {
                case "Modalidad principal" -> "MODALIDAD";
                case "Máximo por sector", "Sector con más denuncias" -> "MAXIMO";
                case "Denuncias del periodo" -> "PERIODO";
                case "Promedio semanal", "Promedio mensual" -> "TENDENCIA";
                case "Sectores" -> "SECTORES";
                case "Oficiales" -> "OFICIALES";
                case "Comisarías" -> "COMISARIAS";
                case "Oficiales activos" -> "OFICIALES";
                case "Valores en catálogos" -> "CATALOGOS";
                default -> "ALL";
            };
        }
    }

    /** Variacion con su flecha y su color: {@code clase} = bueno, malo o neutro; {@code sufijo} = «frente a ayer», «hoy»… */
    public record Delta(String texto, String clase, String icono, String sufijo) { }

    /** Linea de la serie (12 semanas o 7 dias) para la cifra principal (viewBox 96 x 34). */
    public record Spark(String linea, String area, String ux, String uy) { }

    /** Una entrada del libro de ocurrencias de la comisaria. */
    /**
     * Un movimiento del libro de ocurrencias listo para mostrar. El número de la denuncia va como enlace entre «antes»
     * y «despues»; «nota» es el texto que escribió el oficial (las frases automáticas del sistema se omiten).
     */
    public record Movimiento(String hora, String hace, String icono, String tono, String antes, long denunciaId,
                             String despues, String quien, String iniciales, String folio, String nota) { }

    public record Dia(String titulo, List<Movimiento> movimientos) {
        /** Filas de cada columna cuando la lista se parte en dos. */
        public int filas() { return (movimientos.size() + 1) / 2; }
    }

    /** Cifra principal de la portada con su comparación, solo cuando los datos permiten calcularla. */
    public record Principal(String titulo, String valor, String nota, String href, String icono) { }

    /** Una fila de «Requieren su atención» o de expedientes. */
    public record Fila(long id, String anio, String modalidad, String modIcono, String lugar, String hace, String estado,
                       String estadoColor, String estadoIcono, boolean observada, String nota, String boton, String href,
                       boolean primario, String prioridad) {
        public Fila(long id, String anio, String modalidad, String modIcono, String lugar, String hace, String estado,
                    String estadoColor, String estadoIcono, boolean observada, String nota, String boton, String href,
                    boolean primario) {
            this(id, anio, modalidad, modIcono, lugar, hace, estado, estadoColor, estadoIcono, observada, nota, boton, href,
                    primario, null);
        }
    }

    public record Punto(String nombre, double lat, double lon, long total) { }

    /** Ficha de un catalogo en el inicio del administrador. */
    public record CatalogoResumen(String titulo, int valores, String href, String icono, String color, String nota) { }

    /** Barra de un reparto (personal por rango, comisarias por division...): {@code ancho} en porcentaje. */
    public record Reparto(String texto, String valor, String porcentaje, int ancho, String href) { }

    /** Resumen compacto de las divisiones policiales. */
    public record Divisiones(int total, String comisarias, String comisariasPromedio, String oficiales, String oficialesPromedio) { }

    /** Un asunto por revisar. */
    public record Revision(String icono, String texto, int total, String href) { }

    private final PanelAdmin panelAdmin;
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
    private final UiQueryRepository uiq;
    private final Textos textos;

    private final ColaComisario cola;
    private final CasosDelDetective casosDet;
    private final IntervencionRepository intervencionRepo;
    private final Analisis analisis;

    public InicioController(BandejaRepository bandeja, SeguimientoRepository seguimiento, DetalleRepository detalles,
                            RegistroRepository registro, InicioRepository inicio, MapaRepository mapa,
                            AdminRepository admin, Etiquetas etiquetas, Relativo relativo, ObjectMapper json,
                            UiQueryRepository uiq, Textos textos, ColaComisario cola, CasosDelDetective casosDet,
                            IntervencionRepository intervencionRepo, Analisis analisis,
                            PanelAdmin panelAdmin) {
        this.panelAdmin = panelAdmin;
        this.analisis = analisis;
        this.intervencionRepo = intervencionRepo;
        this.casosDet = casosDet;
        this.cola = cola;
        this.uiq = uiq;
        this.textos = textos;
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
    public String inicio(HttpSession s, Model m,
                         @org.springframework.web.bind.annotation.RequestParam(required = false) String periodo) {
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
                case ANALISTA -> analista(m, resumen, acciones, kpis, periodo);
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

    private static final String SIN_PENDIENTES = "No tiene pendientes por ahora.";

    /** Saludo de la mesa: solo lo que requiere accion; las cifras en cero no se mencionan. */
    static List<Trozo> pendientesMesa(int observadas, int porValidar) {
        List<Trozo> r = new ArrayList<>();
        if (observadas > 0) {
            r.add(new Trozo(observadas + (observadas == 1 ? " observada" : " observadas"), true));
            r.add(new Trozo(observadas == 1 ? " espera su corrección" : " esperan su corrección", false));
        }
        if (porValidar > 0) {
            if (observadas > 0) {
                r.add(new Trozo(" y ", false));
                r.add(new Trozo(String.valueOf(porValidar), true));
            } else {
                r.add(new Trozo(porValidar + (porValidar == 1 ? " denuncia" : " denuncias"), true));
            }
            r.add(new Trozo(porValidar == 1 ? " espera la validación del comisario" : " esperan la validación del comisario", false));
        }
        r.add(new Trozo(r.isEmpty() ? SIN_PENDIENTES : ".", false));
        return r;
    }

    static List<Trozo> pendientesComisario(int porValidar, String masAntigua, int sinDetective, int solicitudes) {
        List<List<Trozo>> partes = new ArrayList<>();
        if (porValidar > 0) {
            List<Trozo> p = new ArrayList<>();
            p.add(new Trozo(porValidar + (porValidar == 1 ? " denuncia por validar" : " denuncias por validar"), true));
            if (masAntigua != null) p.add(new Trozo(" (la más antigua espera " + masAntigua + ")", false));
            partes.add(p);
        }
        if (sinDetective > 0) {
            String sustantivo = porValidar > 0 ? "" : (sinDetective == 1 ? " denuncia" : " denuncias");
            partes.add(List.of(new Trozo(sinDetective + sustantivo + " sin detective", true)));
        }
        if (solicitudes > 0) {
            partes.add(List.of(new Trozo(solicitudes + (solicitudes == 1 ? " solicitud" : " solicitudes"), true),
                    new Trozo(" del detective", false)));
        }
        if (partes.isEmpty()) return List.of(new Trozo(SIN_PENDIENTES, false));
        List<Trozo> r = new ArrayList<>(List.of(new Trozo("Tiene ", false)));
        for (int i = 0; i < partes.size(); i++) {
            if (i > 0) r.add(new Trozo(i == partes.size() - 1 ? " y " : ", ", false));
            r.addAll(partes.get(i));
        }
        r.add(new Trozo(".", false));
        return r;
    }

    // ---- Mesa de denuncias -----------------------------------------------------------------------------------------
    private void mesa(SesionUsuario u, Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        Map<String, Integer> c = uiq.conteos(u.rol(), u.oficialId());
        int obs = c.getOrDefault("OBSERVED", 0);
        int espera = c.getOrDefault("WAITING_VALIDATION", 0);
        int tramite = c.getOrDefault("IN_PROGRESS", 0);
        int total = c.entrySet().stream().filter(e -> !esVirtual(e.getKey())).mapToInt(Map.Entry::getValue).sum();
        UiQueryRepository.Movimientos mv = uiq.movimientos(u.rol(), u.oficialId());
        List<Integer> serie = serie(u, m);
        int hoy = mv.registradasHoy();

        m.addAttribute("principal", new Principal("Registradas hoy", String.valueOf(hoy), null, "/mesa", "file-plus"));
        m.addAttribute("principalDelta", delta(hoy - mv.registradasAyer(), false, true, "frente a ayer"));
        m.addAttribute("spark", spark(serie));
        resumen.addAll(pendientesMesa(obs, espera));
        acciones.add(new Accion("Registrar denuncia", "/mesa/registrar", "file-plus", true));
        acciones.add(obs > 0 ? new Accion("Corregir observadas", "/mesa?estado=OBSERVED", "circle-alert", false)
                : new Accion("Ver denuncias", "/mesa", "inbox", false));
        kpis.add(new Kpi("Observadas por corregir", String.valueOf(obs), null, null, "/mesa?estado=OBSERVED",
                delta(mv.observadasHoy() - mv.corregidasHoy(), true, false, "hoy")));
        kpis.add(new Kpi("Esperan validación", String.valueOf(espera), null, null, "/mesa?estado=WAITING_VALIDATION",
                delta(mv.registradasHoy() + mv.corregidasHoy() - mv.observadasHoy() - mv.validadasHoy(), true, false, "hoy")));
        kpis.add(new Kpi("En trámite", String.valueOf(tramite), null, null, "/mesa?estado=IN_PROGRESS",
                delta(mv.validadasHoy() - mv.cerradasHoy(), false, true, "hoy")));
        kpis.add(new Kpi("Total en la comisaría", String.valueOf(total), null, null, "/mesa",
                delta(mv.registradasHoy(), false, true, "nuevas hoy")));

        // Requieren su atencion: primero las observadas, luego las que esperan la validacion del comisario.
        List<Fila> atencion = new ArrayList<>();
        if (obs > 0) {
            for (UiQueryRepository.Fila d : uiq.buscar(u.rol(), u.oficialId(), "OBSERVED", null, null, 1, ATENCION).filas()) {
                atencion.add(filaMesa(d));
            }
        }
        if (atencion.size() < ATENCION && espera > 0) {
            for (UiQueryRepository.Fila d : uiq.buscar(u.rol(), u.oficialId(), "WAITING_VALIDATION", null, null, 1, ATENCION - atencion.size()).filas()) {
                atencion.add(filaMesa(d));
            }
        }
        m.addAttribute("atencion", atencion);
        m.addAttribute("atencionTitulo", "Requieren su atención");
        m.addAttribute("atencionNota", "Observadas primero");

        // Libro de ocurrencias (status_history de la comisaria; el folio es el id del registro).
        m.addAttribute("dias", dias(uiq.libro(u.rol(), u.oficialId(), 5), LocalDate.now(Relativo.LIMA), relativo, etiquetas));

        // Mini-mapa: las denuncias de la comisaria (sin datos personales), agrupadas en el cliente.
        List<Map<String, Object>> pts = new ArrayList<>();
        for (UiQueryRepository.PuntoDenuncia p : uiq.puntos(u.rol(), u.oficialId(), 400)) {
            pts.add(Map.of("id", p.id(), "lat", p.lat(), "lon", p.lon(), "m", p.modalidad(), "e", p.estado()));
        }
        try {
            m.addAttribute("puntosJson", json.writeValueAsString(pts));
        } catch (JsonProcessingException e) {
            m.addAttribute("puntosJson", "[]");
        }
        m.addAttribute("puntosTotal", pts.size());
        m.addAttribute("sectoresJson", sectoresJson(u));
    }

    /** Serie de 12 semanas (script 39); si el script aun no esta instalado, se usan los 7 ultimos dias. */
    private List<Integer> serie(SesionUsuario u, Model m) throws SQLException {
        try {
            List<Integer> s = uiq.registradasPorSemana(u.rol(), u.oficialId(), 12);
            m.addAttribute("serieNota", "Últimas 12 semanas");
            m.addAttribute("serieValores", valores(s));
            return s;
        } catch (SQLException e) {
            log.info("Serie semanal no disponible (ORA-{}); se usan los ultimos 7 dias", String.format("%05d", e.getErrorCode()));
            m.addAttribute("serieNota", "Últimos 7 días");
            List<Integer> d = uiq.registradasPorDia(u.rol(), u.oficialId(), 7);
            m.addAttribute("serieValores", valores(d));
            return d;
        }
    }

    private static String valores(List<Integer> serie) {
        return serie.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
    }

    /**
     * Movimientos agrupados por día: hoy y ayer; si no hubo en esos dos días, el último con actividad.
     * Las entradas llegan de la más reciente a la más antigua.
     */
    static List<Dia> dias(List<UiQueryRepository.EntradaLibro> entradas, LocalDate hoy, Relativo relativo, Etiquetas etiquetas) {
        Map<LocalDate, List<Movimiento>> porDia = new java.util.LinkedHashMap<>();
        for (UiQueryRepository.EntradaLibro e : entradas) {
            LocalDate dia = e.fecha().toLocalDate();
            boolean reciente = !dia.isBefore(hoy.minusDays(1));
            if (!reciente && !porDia.isEmpty() && !porDia.containsKey(dia)) break;
            String texto = accion(e.accion(), e.denunciaId());
            String id = String.valueOf(e.denunciaId());
            int i = texto.lastIndexOf(id);
            String[] marca = marca(e.accion());
            porDia.computeIfAbsent(dia, k -> new ArrayList<>()).add(new Movimiento(
                    e.fecha().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")), relativo.hace(e.fecha()),
                    marca[0], marca[1], texto.substring(0, i), e.denunciaId(), texto.substring(i + id.length()),
                    corto(e.rango(), e.nombre(), e.apellido()), inicial(e.nombre()) + inicial(e.apellido()),
                    String.format("%04d", e.folio() % 10000), etiquetas.notaPropia(e.nota())));
        }
        var largo = java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", java.util.Locale.of("es", "PE"));
        return porDia.entrySet().stream().map(x -> new Dia(
                x.getKey().equals(hoy) ? "Hoy" : x.getKey().equals(hoy.minusDays(1)) ? "Ayer" : x.getKey().format(largo),
                x.getValue())).toList();
    }

    /** Icono y tono de cada tipo de movimiento. */
    private static String[] marca(String codigo) {
        return switch (codigo == null ? "" : codigo) {
            case "REGISTER" -> new String[] {"file-plus", "azul"};
            case "CORRECT" -> new String[] {"notebook-pen", "oro"};
            case "VALIDATE" -> new String[] {"badge-check", "verde"};
            case "OBSERVE" -> new String[] {"circle-alert", "rojo"};
            case "ASSIGN" -> new String[] {"user-plus", "ambar"};
            case "PROGRESS" -> new String[] {"clipboard-list", "azul"};
            case "SCHEDULE" -> new String[] {"calendar-clock", "azul"};
            case "REFER" -> new String[] {"gavel", "oro"};
            case "RESOLVE" -> new String[] {"circle-check", "verde"};
            default -> new String[] {"folder-open", "gris"};
        };
    }

    private static String inicial(String t) {
        return t == null || t.isBlank() ? "" : t.substring(0, 1).toUpperCase();
    }

    /** Poligonos de los sectores de la comisaria: el mini-mapa se ajusta a esa area. */
    private String sectoresJson(SesionUsuario u) throws SQLException {
        List<Map<String, Object>> geo = new ArrayList<>();
        for (UiQueryRepository.SectorGeo g : uiq.sectoresGeoJson(u.rol(), u.oficialId())) {
            geo.add(Map.of("id", g.id(), "nombre", g.nombre(), "geojson", g.geojson() == null ? "" : g.geojson()));
        }
        try {
            return json.writeValueAsString(geo);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    private static boolean esVirtual(String k) {
        return "OBSERVED".equals(k) || "WAITING_VALIDATION".equals(k) || "IN_PROGRESS".equals(k);
    }

    private Fila filaMesa(UiQueryRepository.Fila d) {
        var mo = etiquetas.modalidad(d.modalidad());
        var es = etiquetas.estado(d.estado());
        String nota = null;   // como en el prototipo, la lista de atención no repite el motivo
        return new Fila(d.id(), String.valueOf(d.anio()), mo.texto(), mo.icono(), textos.direccion(d.direccion()),
                relativo.hace(d.registrada()), es.texto(), es.color(), es.icono(), d.observada(), nota,
                d.observada() ? "Corregir" : "Ver detalle", "/mesa?q=" + d.id(), d.observada(), d.prioridad());
    }

    static Delta delta(int n, boolean subeMalo, boolean neutro, String sufijo) {
        String icono = n > 0 ? "arrow-up-right" : n < 0 ? "arrow-down-right" : "minus";
        String clase = neutro || n == 0 ? "neutro" : ((n > 0) == subeMalo ? "malo" : "bueno");
        return new Delta((n > 0 ? "+" : n < 0 ? "−" : "") + Math.abs(n), clase, icono, sufijo);
    }

    /** Polilinea y area de la serie, en un recuadro de 96 x 34 como la del prototipo. */
    static Spark spark(List<Integer> v) {
        if (v.size() < 2) return null;
        int mx = v.stream().mapToInt(Integer::intValue).max().orElse(1), mn = v.stream().mapToInt(Integer::intValue).min().orElse(0);
        double r = (mx - mn) == 0 ? 1 : (mx - mn);
        StringBuilder l = new StringBuilder();
        double ux = 0, uy = 0;
        for (int i = 0; i < v.size(); i++) {
            ux = i * 96.0 / (v.size() - 1);
            uy = 34 - 4 - (v.get(i) - mn) / r * (34 - 10);
            l.append(String.format(java.util.Locale.ROOT, "%.1f,%.1f ", ux, uy));
        }
        String linea = l.toString().trim();
        return new Spark(linea, "0,34 " + linea + " 96,34", String.format(java.util.Locale.ROOT, "%.1f", ux),
                String.format(java.util.Locale.ROOT, "%.1f", uy));
    }

    private static String accion(String codigo, long id) {
        return switch (codigo == null ? "" : codigo) {
            case "REGISTER" -> "Registró la denuncia " + id;
            case "OBSERVE" -> "Observó la denuncia " + id;
            case "CORRECT" -> "Corrigió la denuncia " + id;
            case "VALIDATE" -> "Validó la denuncia " + id;
            case "ASSIGN" -> "Asignó detective a la " + id;
            case "PROGRESS" -> "Registró un avance en la " + id;
            case "SCHEDULE" -> "Programó una intervención en la " + id;
            case "REFER" -> "Derivó a fiscalía la " + id;
            case "RESOLVE" -> "Resolvió la denuncia " + id;
            case "ARCHIVE" -> "Archivó la denuncia " + id;
            default -> "Movimiento en la denuncia " + id;
        };
    }

    /** «Sub. C. Mendoza»: grado abreviado, inicial del nombre y primer apellido. */
    private static String corto(String rango, String nombre, String apellido) {
        String grado = switch (rango == null ? "" : rango) {
            case "SUBOFFICER" -> "Sub.";
            case "SUBOFFICER_1" -> "S1";
            case "SUBOFFICER_2" -> "S2";
            case "SERGEANT" -> "Sgto.";
            case "LIEUTENANT" -> "Tte.";
            case "CAPTAIN" -> "Cap.";
            case "COMMANDER" -> "Cmdte.";
            default -> "";
        };
        String ap = apellido == null ? "" : apellido.split("\\s+")[0];
        return (grado.isEmpty() ? "" : grado + " ") + (nombre == null || nombre.isEmpty() ? "" : nombre.charAt(0) + ". ") + ap;
    }

    // ---- Comisario -------------------------------------------------------------------------------------------------
    private void comisario(SesionUsuario u, Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        // WAITING_VALIDATION = registradas sin las observadas (una corregida por la mesa vuelve a contar).
        Map<String, Integer> c = uiq.conteos(u.rol(), u.oficialId());
        int porValidar = c.getOrDefault("WAITING_VALIDATION", 0);
        int sinDetective = c.getOrDefault("VALIDATED_BY_STATION", 0);
        int activas = c.getOrDefault("UNDER_INVESTIGATION", 0) + c.getOrDefault("INTERVENTION_SCHEDULED", 0);
        List<SolicitudPendiente> pendientes = seguimiento.pendientes(u.rol(), u.oficialId());

        List<UiQueryRepository.Fila> pendiente = cola.todas(u, "PENDING_ACTION");
        List<UiQueryRepository.Fila> esperando = ColaComisario.porValidar(pendiente);
        long fueraDePlazo = esperando.stream().filter(ColaComisario::masDe24h).count();
        String masAntigua = esperando.isEmpty() ? null : relativo.hace(esperando.get(0).enEstadoDesde()).replaceFirst("^hace ", "");

        resumen.addAll(pendientesComisario(porValidar, masAntigua, sinDetective, pendientes.size()));
        if (porValidar + sinDetective + pendientes.size() > 0) {
            acciones.add(new Accion("Atender pendientes", "/comisario", "inbox", true));
            acciones.add(new Accion("Ver todas", "/comisario?estado=ALL", "list", false));
        } else {
            acciones.add(new Accion("Ver denuncias", "/comisario?estado=ALL", "inbox", true));
        }
        String plazo = masAntigua == null ? null : "La más antigua espera " + masAntigua + " · "
                + (fueraDePlazo == 0 ? "todas dentro del plazo de 24 h"
                        : fueraDePlazo == 1 ? "1 pasó las 24 h" : fueraDePlazo + " pasaron las 24 h");
        m.addAttribute("principal", new Principal("Por validar", String.valueOf(porValidar), plazo,
                "/comisario?estado=WAITING_VALIDATION", "badge-check"));
        UiQueryRepository.Movimientos mv = uiq.movimientos(u.rol(), u.oficialId());
        m.addAttribute("principalDelta", delta(mv.registradasHoy() + mv.corregidasHoy() - mv.observadasHoy() - mv.validadasHoy(),
                true, false, "frente a ayer"));
        m.addAttribute("spark", spark(serie(u, m)));
        kpis.add(new Kpi("Sin detective", String.valueOf(sinDetective), null, null, "/comisario?estado=VALIDATED_BY_STATION"));
        kpis.add(new Kpi("Solicitudes del detective", String.valueOf(pendientes.size()), null, null, "/comisario?estado=HAS_REQUEST"));
        kpis.add(new Kpi("Activas en la comisaría", String.valueOf(activas), null, null, "/comisario?estado=UNDER_INVESTIGATION"));

        // Prioridad del día: lo pendiente por prioridad y, a igual prioridad, lo que más espera.
        Map<Long, SolicitudPendiente> porCaso = new java.util.HashMap<>();
        pendientes.forEach(p -> porCaso.putIfAbsent(p.denunciaId(), p));
        List<Fila> atencion = new ArrayList<>();
        pendiente.stream()
                .sorted(Comparator.<UiQueryRepository.Fila>comparingInt(d -> pesoPrioridad(d.prioridad()))
                        .thenComparing(UiQueryRepository.Fila::enEstadoDesde))
                .limit(ATENCION)
                .forEach(d -> atencion.add(filaComisario(d, porCaso.get(d.id()))));
        m.addAttribute("atencion", atencion);
        m.addAttribute("atencionTitulo", "Prioridad del día");
        m.addAttribute("atencionNota", "Por prioridad y tiempo de espera");

        // Derivación a Fiscalía: primero las solicitudes que esperan su decisión; después las últimas derivadas.
        List<Fila> fiscalia = new ArrayList<>();
        for (SolicitudPendiente p : pendientes) {
            if (!"REFERRAL".equals(p.tipo()) || fiscalia.size() >= DERIVACIONES) continue;
            var mo = etiquetas.modalidad(p.modalidad());
            var es = etiquetas.estado(p.estadoCaso());
            fiscalia.add(new Fila(p.denunciaId(), "", mo.texto(), mo.icono(), p.sector(), relativo.hace(p.solicitada()),
                    es.texto(), es.color(), es.icono(), false, "Pide " + p.solicitante(), "Resolver",
                    "/comisario/denuncia/" + p.denunciaId(), true));
        }
        m.addAttribute("porDerivar", fiscalia.size());
        if (fiscalia.size() < DERIVACIONES) {
            for (Denuncia d : bandeja.pagina(u.rol(), u.oficialId(), "REFERRED_TO_PROSECUTOR", 1, DERIVACIONES - fiscalia.size()).filas()) {
                fiscalia.add(fila(d, "/comisario", "Ver", false));
            }
        }
        m.addAttribute("fiscalia", fiscalia);
        m.addAttribute("fiscaliaTotal", c.getOrDefault("REFERRED_TO_PROSECUTOR", 0));
        // Los más cargados primero; la lista completa está en la página Detectives.
        var todos = new ArrayList<>(detalles.detectives(u.rol(), u.oficialId()));
        todos.sort(Comparator.comparingInt(pe.edu.unmsm.sigdae.inbox.DetectiveCarga::activos).reversed());
        m.addAttribute("detectivesTotal", todos.size());
        m.addAttribute("detectives", todos.subList(0, Math.min(8, todos.size())));
        mapaComisaria(u, m);
        m.addAttribute("sectoresJson", sectoresJson(u));
    }

    private Fila filaComisario(UiQueryRepository.Fila d, SolicitudPendiente p) {
        var mo = etiquetas.modalidad(d.modalidad());
        var es = etiquetas.estado(d.estado());
        String nota = p == null ? null
                : ("ARCHIVE".equals(p.tipo()) ? "Solicitud de archivo" : "Solicitud de derivación") + " · " + p.solicitante();
        return new Fila(d.id(), String.valueOf(d.anio()), mo.texto(), mo.icono(), textos.direccion(d.direccion()),
                "espera " + relativo.hace(d.enEstadoDesde()).replaceFirst("^hace ", ""), es.texto(), es.color(), es.icono(),
                false, nota, BandejaController.decision(d), "/comisario/denuncia/" + d.id(), true, d.prioridad());
    }

    private static int pesoPrioridad(String p) {
        return switch (p == null ? "" : p) {
            case "HIGH" -> 0;
            case "MEDIUM" -> 1;
            case "LOW" -> 2;
            default -> 3;
        };
    }

    // ---- Detective -------------------------------------------------------------------------------------------------
    private void detective(SesionUsuario u, Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        var carga = seguimiento.carga(u.rol(), u.oficialId());
        Map<String, Integer> c = seguimiento.conteos(u.rol(), u.oficialId());
        List<Caso> todos = casosDet.todos(u);
        List<Caso> activos = todos.stream().filter(k -> CasosDelDetective.activo(k.estado())).toList();
        int programadas = c.getOrDefault("INTERVENTION_SCHEDULED", 0);
        long pendientes = activos.stream().filter(k -> k.solicitudPendiente() != null).count();

        resumen.add(new Trozo("Lleva ", false));
        resumen.add(new Trozo(carga.activos() + " de " + carga.limite() + " casos activos", true));
        if (programadas > 0) {
            resumen.add(new Trozo(" y tiene ", false));
            resumen.add(new Trozo(programadas + (programadas == 1 ? " caso" : " casos") + " en estado «Intervención programada»", true));
        }
        resumen.add(new Trozo(". ", false));
        if (pendientes > 0) {
            resumen.add(new Trozo("Espera la respuesta del comisario a " + pendientes + (pendientes == 1 ? " solicitud." : " solicitudes."), false));
        }
        acciones.add(new Accion("Ver mis casos", "/detective", "folder-open", true));
        int libres = Math.max(0, carga.limite() - carga.activos());
        m.addAttribute("carga", carga);
        m.addAttribute("principal", new Principal("Casos activos", carga.activos() + "/" + carga.limite(),
                libres == 0 ? "Sin cupo: no puede recibir más casos" : libres + (libres == 1 ? " cupo libre" : " cupos libres"), "/detective", "folder-open"));
        kpis.add(new Kpi("En investigación", String.valueOf(c.getOrDefault("UNDER_INVESTIGATION", 0)), null, null,
                "/detective?estado=UNDER_INVESTIGATION"));
        kpis.add(new Kpi("Derivadas a fiscalía", String.valueOf(c.getOrDefault("REFERRED_TO_PROSECUTOR", 0)), null, null,
                "/detective?estado=REFERRED_TO_PROSECUTOR"));
        kpis.add(new Kpi("Solicitudes al comisario", pendientes == 0 ? "Sin solicitudes pendientes" : String.valueOf(pendientes),
                null, null, "/detective"));
        if (programadas > 0) {
            kpis.add(new Kpi("Intervención programada", String.valueOf(programadas), null, null,
                    "/detective?estado=INTERVENTION_SCHEDULED"));
        }

        // Expedientes a su cargo: los activos que llevan más tiempo sin cambios.
        List<CasosDelDetective.Ficha> fichas = new ArrayList<>(casosDet.fichas(u, activos));
        fichas.sort(Comparator.comparing(CasosDelDetective.Ficha::ultimoCambio));
        m.addAttribute("fichas", fichas.subList(0, Math.min(EXPEDIENTES, fichas.size())));
        m.addAttribute("fichasTotal", fichas.size());

        List<Intervencion> intervenciones = intervencionRepo.mias(u.rol(), u.oficialId()).orElse(List.of());
        List<Intervencion> proximas = Intervencion.proximas(intervenciones);
        if (!proximas.isEmpty()) {
            m.addAttribute("proximasInt", proximas);
            m.addAttribute("casoInt", todos.stream().collect(java.util.stream.Collectors.toMap(Caso::id, k -> k)));
            m.addAttribute("ahora", java.time.LocalDateTime.now(Relativo.LIMA));
        }
        m.addAttribute("intDeCaso", intervenciones.stream().collect(java.util.stream.Collectors.groupingBy(Intervencion::denunciaId))
                .entrySet().stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,
                        e -> Intervencion.destacada(e.getValue()).orElseThrow())));

        var pedidos = casosDet.solicitudes(u, todos);
        m.addAttribute("pedidos", pedidos.subList(0, Math.min(5, pedidos.size())));
        m.addAttribute("pedidosTotal", pedidos.size());

        var marcadores = casosDet.marcadores(activos, casosDet.puntos(u));
        m.addAttribute("casosJson", casosDet.json(marcadores));
        m.addAttribute("conPunto", marcadores.size());
        m.addAttribute("sinPunto", activos.size() - marcadores.size());
        Map<String, String> leyenda = new java.util.TreeMap<>();
        marcadores.forEach(p -> leyenda.put((String) p.get("modalidad"), (String) p.get("color")));
        m.addAttribute("leyenda", leyenda);
        m.addAttribute("sectoresJson", sectoresJson(u));
    }

    // ---- Analista ---------------------------------------------------------------------------------------------------
    private void analista(Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis, String periodo) throws SQLException {
        Periodo p = Periodo.de(periodo);
        Periodo.Rango r = analisis.rango(p);
        Analisis.Variacion total = analisis.variacion(r);
        String mapaUrl = "/analista?periodo=" + p.codigo(), reportesUrl = "/analista/reportes?periodo=" + p.codigo();
        m.addAttribute("periodo", p);
        m.addAttribute("periodos", Periodo.values());
        m.addAttribute("rango", r);
        m.addAttribute("total", total);
        m.addAttribute("miniDesde", r.desde().toString());
        resumen.add(new Trozo((p == Periodo.TODO ? "En todo el periodo" : p == Periodo.ANIO ? "En el último año" : "En los últimos 90 días")
                + " (" + r.texto() + ") se registraron ", false));
        resumen.add(new Trozo(String.format("%,d denuncias", total.actual()), true));
        resumen.add(new Trozo(".", false));
        acciones.add(new Accion("Abrir mapa del delito", mapaUrl, "map", true));
        acciones.add(new Accion("Reportes", reportesUrl, "chart-column", false));
        if (total.actual() == 0) {
            return;
        }
        Analisis.Tendencia t = analisis.tendencia(r, p == Periodo.TODO);
        List<Analisis.Fila> mods = analisis.modalidades(r);
        List<Analisis.Sector> sectores = analisis.sectores(r);

        kpis.add(new Kpi("Denuncias del periodo", String.format("%,d", total.actual()), null,
                total.antes() == null ? "sin periodo anterior comparable" : total.antes() == 0 ? "sin datos en el periodo anterior" : null,
                mapaUrl, variacion(total)));
        Analisis.Fila principalMod = mods.get(0);
        kpis.add(new Kpi("Modalidad principal", principalMod.texto(), null, Math.round(principalMod.pct()) + " % de las denuncias", reportesUrl));
        Analisis.Sector sector = sectores.get(0);
        kpis.add(new Kpi("Sector con más denuncias", sector.nombre(), null,
                sector.v().actual() + " en el periodo" + (sector.v().antes() == null ? "" : " · " + sector.v().antes() + " en el anterior"),
                mapaUrl + "&sector=" + sector.id()));
        if (t.promedio() != null) {
            String nombre = t.unidad().equals("mes") ? "Promedio mensual" : "Promedio semanal";
            kpis.add(new Kpi(nombre, String.format("%,.1f", t.promedio()), null, t.sentido(), reportesUrl));
            if (t.recta() != null) {
                m.addAttribute("detalleTendencia", String.format("Pendiente %+.2f por %s · R² %.2f",
                        t.recta().pendiente(), t.unidad(), t.recta().r2()));
            }
        }
        m.addAttribute("tendencia", t);
        try {
            m.addAttribute("tendenciaJson", json.writeValueAsString(t));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        m.addAttribute("ranking", sectores.subList(0, Math.min(8, sectores.size())));
        m.addAttribute("modalidades", mods);
    }

    /** Variación frente al periodo anterior: en delitos, subir es malo y bajar es bueno. */
    private static Delta variacion(Analisis.Variacion v) {
        Long pct = v.porcentaje();
        if (pct == null) return null;
        return new Delta((pct > 0 ? "+" : "") + pct + " %", pct > 0 ? "malo" : pct < 0 ? "bueno" : "neutro",
                pct > 0 ? "arrow-up-right" : pct < 0 ? "arrow-down-right" : "minus", "frente a " + String.format("%,d", v.antes()));
    }

    // ---- Administrador de datos -----------------------------------------------------------------------------------
    private void admin(Model m, List<Trozo> resumen, List<Accion> acciones, List<Kpi> kpis) throws SQLException {
        PanelAdmin.Panel p = panelAdmin.datos();
        resumen.add(new Trozo("El sistema tiene ", false));
        resumen.add(new Trozo(miles(p.oficialesActivos()) + " oficiales activos", true));
        resumen.add(new Trozo(" en " + miles(p.comisarias().size()) + " comisarías y " + miles(p.sectores()) + " sectores.", false));
        if (p.pendientes() > 0) {
            resumen.add(new Trozo(" Hay ", false));
            resumen.add(new Trozo(p.pendientes() == 1 ? "1 asunto por revisar" : p.pendientes() + " asuntos por revisar", true));
            resumen.add(new Trozo(".", false));
        }
        acciones.add(new Accion("Gestionar catálogos", "/admin", "database", true));
        acciones.add(new Accion("Personal", "/admin/personal", "users", false));
        acciones.add(new Accion("Geografía", "/admin/geografia", "map-pinned", false));

        kpis.add(new Kpi("Oficiales activos", miles(p.oficialesActivos()), null,
                miles(p.oficialesInactivos()) + (p.oficialesInactivos() == 1 ? " inactivo" : " inactivos"), "/admin/personal?estado=ACTIVE"));
        kpis.add(new Kpi("Comisarías", miles(p.comisarias().size()), null,
                "en " + p.divisiones().size() + " divisiones", "/admin/geografia"));
        kpis.add(new Kpi("Sectores", miles(p.sectores()), null, null, "/admin/geografia?vista=sectores"));
        kpis.add(new Kpi("Valores en catálogos", miles(p.valores()), null, "en " + p.catalogos().size() + " catálogos", "/admin"));

        List<Revision> revisar = new ArrayList<>();
        revisar.add(new Revision("map-pin", "Comisarías sin sectores", p.sinSectores().size(), "/admin/geografia?ver=sin-sectores"));
        revisar.add(new Revision("users", "Comisarías sin oficiales", p.sinOficiales().size(), "/admin/geografia?ver=sin-oficiales"));
        revisar.add(new Revision("shield-alert", "Comisarías sin comandante activo", p.sinComandante().size(), "/admin/geografia?ver=sin-comandante"));
        revisar.add(new Revision("user-x", "Oficiales inactivos con casos activos", p.inactivosConCasos().size(), "/admin/personal?estado=INACTIVE"));
        revisar.add(new Revision("users-round", "Oficiales con nombre repetido en su comisaría", p.repetidos(), "/admin/personal?repetidos=1"));
        m.addAttribute("revisar", revisar);

        List<CatalogoResumen> cats = new ArrayList<>();
        p.catalogos().forEach((c, items) -> {
            long sinUso = items.stream().filter(i -> i.enUso() == 0).count();
            String nota = !c.editable() ? "solo lectura" : sinUso == 0 ? "todos en uso" : sinUso + " sin uso";
            cats.add(new CatalogoResumen(c.titulo(), items.size(), "/admin?tipo=" + c.slug(), c.icono(), c.color(), nota));
        });
        m.addAttribute("catalogos", cats);
        m.addAttribute("porRango", reparto(p.catalogos().get(Catalogo.RANGOS), etiquetas::rango, "rango",
                java.util.Comparator.comparingInt(i -> etiquetas.ordenRango(i.nombre()))));
        m.addAttribute("porEspecialidad", reparto(p.catalogos().get(Catalogo.ESPECIALIDADES), etiquetas::especialidad,
                "especialidad", (x, y) -> Long.compare(y.enUso(), x.enUso())));
        var porDivision = p.divisiones().stream().mapToLong(d -> d.comisarias()).summaryStatistics();
        var porComisaria = p.comisarias().stream().mapToLong(c -> c.oficiales()).summaryStatistics();
        m.addAttribute("divisiones", new Divisiones(p.divisiones().size(), rango(porDivision), decimal(porDivision.getAverage()),
                rango(porComisaria), decimal(porComisaria.getAverage())));
    }

    private static String rango(java.util.LongSummaryStatistics s) {
        return s.getCount() == 0 ? "—" : s.getMin() == s.getMax() ? miles(s.getMin()) : miles(s.getMin()) + " a " + miles(s.getMax());
    }

    private static String decimal(double v) {
        return String.format(java.util.Locale.US, "%.1f", v).replace('.', ',');
    }

    private static List<Reparto> reparto(List<pe.edu.unmsm.sigdae.admin.Datos.Item> items,
                                         java.util.function.Function<String, String> nombre, String filtro,
                                         java.util.Comparator<pe.edu.unmsm.sigdae.admin.Datos.Item> orden) {
        long max = items.stream().mapToLong(i -> i.enUso()).max().orElse(1);
        long total = items.stream().mapToLong(i -> i.enUso()).sum();
        return items.stream().sorted(orden).map(i -> {
            double pct = 100.0 * i.enUso() / Math.max(1, total);
            return new Reparto(nombre.apply(i.nombre()), miles(i.enUso()),
                    i.enUso() > 0 && pct < 0.1 ? "<0,1 %" : decimal(pct) + " %",
                    (int) Math.round(100.0 * i.enUso() / Math.max(1, max)), "/admin/personal?" + filtro + "=" + i.id());
        }).toList();
    }

    private static String miles(long n) {
        return String.format(java.util.Locale.US, "%,d", n).replace(',', '.');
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
