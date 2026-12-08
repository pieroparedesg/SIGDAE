package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.unmsm.sigdae.admin.AdminException;
import pe.edu.unmsm.sigdae.admin.AdminRepository;
import pe.edu.unmsm.sigdae.admin.Catalogo;
import pe.edu.unmsm.sigdae.admin.Datos.Item;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.Opcion;

/** Personal: listar oficiales, crear y editar (rango, comisaria, especialidad, activo o inactivo). */
@Controller
public class AdminPersonalController {

    private static final Logger log = LoggerFactory.getLogger(AdminPersonalController.class);
    private static final int MAX_RESULTADOS = 20;

    /** Valores del formulario tal como llegan (texto), para validarlos y volver a mostrarlos. */
    public record FormOficial(String cip, String nombres, String apellidos, String comisariaId, String rangoId,
                              String especialidadId, String supervisorId, String estado) {
        static FormOficial vacio() {
            return new FormOficial("", "", "", "", "", "", "", "ACTIVE");
        }

        static FormOficial de(Oficial o) {
            return new FormOficial(o.cip(), o.nombres(), o.apellidos(), String.valueOf(o.comisariaId()),
                    String.valueOf(o.rangoId()), String.valueOf(o.especialidadId()),
                    o.supervisorId() == null ? "" : String.valueOf(o.supervisorId()), o.estado());
        }
    }

    private final AdminRepository repo;
    private final Etiquetas etiquetas;

    private final Nomina nomina;
    private final PanelAdmin panel;

    public AdminPersonalController(AdminRepository repo, Etiquetas etiquetas, Nomina nomina, PanelAdmin panel) {
        this.panel = panel;
        this.repo = repo;
        this.nomina = nomina;
        this.etiquetas = etiquetas;
    }

    // ---- vista por comisaria y buscador --------------------------------------------------------------------------------
    /** Coincidencias del buscador: se muestran hasta {@link #MAX_RESULTADOS} de {@code total}. */
    public record Resultados(List<Oficial> filas, int total) { }

    @GetMapping("/admin/personal")
    public String personal(@RequestParam(required = false) String comisaria, @RequestParam(required = false) String oficial,
                           @RequestParam(required = false) String rango, @RequestParam(required = false) String especialidad,
                           @RequestParam(required = false) String estado, @RequestParam(required = false) String q,
                           @RequestParam(required = false) String ver, @RequestParam(defaultValue = "0") int pagina,
                           HttpSession s, Model m) {
        m.addAttribute("u", sesion(s));
        m.addAttribute("filtros", Map.of("rango", nz(rango), "especialidad", nz(especialidad), "estado", nz(estado),
                "q", limpio(q), "ver", nz(ver)));
        try {
            var comisarias = panel.datos().comisarias();
            Nomina.Datos n = nomina.datos();
            Long marcado = largo(oficial);
            Long pedida = largo(comisaria) != null ? largo(comisaria) : n.oficiales().stream()
                    .filter(o -> marcado != null && o.id() == marcado).map(Oficial::comisariaId).findFirst().orElse(null);
            var elegida = comisarias.stream().filter(x -> pedida != null && x.id() == pedida).findFirst()
                    .orElse(comisarias.isEmpty() ? null : comisarias.get(0));
            Predicate<Oficial> filtro = filtro(rango, especialidad, estado);
            boolean buscando = !limpio(q).isEmpty() || !limpio(ver).isEmpty();
            m.addAttribute("renglones", PersonalComisaria.renglones(comisarias, n.oficiales()));
            if (elegida != null) {
                m.addAttribute("elegida", elegida);
                m.addAttribute("marcado", marcado);
                // un solo juego de filtros: el mismo para la busqueda y para el listado de la comisaria abierta
                m.addAttribute("tituloFiltro", tituloFiltro(n.oficiales(), rango, especialidad, estado));
                m.addAttribute("detalle", PersonalComisaria.detalle(elegida.id(), n.oficiales(), etiquetas,
                        filtro, marcado, pagina));
            }
            if (buscando) {
                m.addAttribute("res", resultados(n, q, ver, filtro));
            }
            opciones(m);
        } catch (SQLException e) {
            log.warn("No se pudo leer el personal (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", AdminCatalogosController.MSG_BD);
        }
        return "admin-personal";
    }

    /** Solo el bloque de resultados, para el buscador que responde mientras se escribe. */
    @GetMapping("/admin/personal/buscar")
    public String buscar(@RequestParam(required = false) String rango, @RequestParam(required = false) String especialidad,
                         @RequestParam(required = false) String estado, @RequestParam(required = false) String q,
                         @RequestParam(required = false) String ver, Model m) throws SQLException {
        if (!limpio(q).isEmpty() || !limpio(ver).isEmpty()) {
            m.addAttribute("res", resultados(nomina.datos(), q, ver, filtro(rango, especialidad, estado)));
        }
        return "admin-personal :: resultados";
    }

    private static Predicate<Oficial> filtro(String rango, String especialidad, String estado) {
        Long r = largo(rango), e = largo(especialidad);
        boolean conEstado = "ACTIVE".equals(estado) || "INACTIVE".equals(estado);
        boolean base = PersonalComisaria.BASE.equals(rango);
        return o -> (r == null || o.rangoId() == r) && (!base || PersonalComisaria.deBase(o))
                && (e == null || o.especialidadId() == e)
                && (!conEstado || o.estado().equals(estado));
    }

    /** Texto del filtro puesto; vacio si no hay ninguno. */
    private String tituloFiltro(List<Oficial> oficiales, String rango, String especialidad, String estado) {
        Long r = largo(rango), e = largo(especialidad);
        String enRango = PersonalComisaria.BASE.equals(rango) ? PersonalComisaria.BASE : r == null ? null
                : oficiales.stream().filter(o -> o.rangoId() == r).findFirst()
                        .map(o -> PersonalComisaria.plural(o.rango(), etiquetas.rango(o.rango()))).orElse("Rango elegido");
        String enEspecialidad = e == null ? null : oficiales.stream().filter(o -> o.especialidadId() == e).findFirst()
                .map(o -> etiquetas.especialidad(o.especialidad())).orElse("Especialidad elegida");
        return PersonalComisaria.titulo(estado, enRango, enEspecialidad);
    }

    /** {@code ver}: las dos comprobaciones del inicio que enlazan aqui (nombres repetidos, inactivos con casos). */
    private Resultados resultados(Nomina.Datos n, String q, String ver, Predicate<Oficial> filtro) {
        List<Oficial> base = n.oficiales();
        if ("repetidos".equals(ver)) {
            base = base.stream().filter(o -> n.repetidos().contains(o.id())).toList();
        } else if ("inactivos-con-casos".equals(ver)) {
            base = base.stream().filter(o -> "INACTIVE".equals(o.estado()) && o.casosActivos() > 0).toList();
        }
        List<Oficial> todos = Nomina.buscar(base, q).stream().filter(filtro)
                .sorted(Comparator.<Oficial>comparingInt(o -> etiquetas.ordenRango(o.rango()))
                        .thenComparing(o -> Nomina.plano(o.apellidos())).thenComparing(o -> Nomina.plano(o.nombres())))
                .toList();
        return new Resultados(todos.stream().limit(MAX_RESULTADOS).toList(), todos.size());
    }

    // ---- crear / editar -----------------------------------------------------------------------------------------------
    @GetMapping("/admin/personal/nuevo")
    public String nuevo(HttpSession s, Model m) {
        return formulario(sesion(s), null, FormOficial.vacio(), Map.of(), null, m);
    }

    @GetMapping("/admin/personal/{id}")
    public String editar(@PathVariable long id, HttpSession s, Model m, RedirectAttributes ra) {
        try {
            Optional<Oficial> o = repo.oficial(id);
            if (o.isEmpty()) {
                ra.addFlashAttribute("error", "El oficial indicado ya no existe.");
                return "redirect:/admin/personal";
            }
            return formulario(sesion(s), o.get(), FormOficial.de(o.get()), Map.of(), null, m);
        } catch (SQLException e) {
            log.warn("No se pudo leer el oficial (ORA-{})", String.format("%05d", e.getErrorCode()));
            ra.addFlashAttribute("error", AdminCatalogosController.MSG_BD);
            return "redirect:/admin/personal";
        }
    }

    @PostMapping("/admin/personal/nuevo")
    public String crear(@ModelAttribute FormOficial f, HttpSession s, Model m, RedirectAttributes ra) {
        return guardar(null, f, s, m, ra);
    }

    @PostMapping("/admin/personal/{id}")
    public String actualizar(@PathVariable long id, @ModelAttribute FormOficial f, HttpSession s, Model m, RedirectAttributes ra) {
        return guardar(id, f, s, m, ra);
    }

    private String guardar(Long id, FormOficial f, HttpSession s, Model m, RedirectAttributes ra) {
        SesionUsuario u = sesion(s);
        Oficial actual = null;
        try {
            if (id != null) {
                Optional<Oficial> o = repo.oficial(id);
                if (o.isEmpty()) {
                    ra.addFlashAttribute("error", "El oficial indicado ya no existe.");
                    return "redirect:/admin/personal";
                }
                actual = o.get();
            }
            Map<String, String> errores = new java.util.LinkedHashMap<>();
            Oficial nuevo = validar(id, f, actual, errores);
            if (!errores.isEmpty()) {
                return formulario(u, actual, f, errores, "Revise los campos marcados.", m);
            }
            if (id == null) {
                long creado = repo.crearOficial(nuevo);
                ra.addFlashAttribute("exito", "Se creó el oficial CIP " + nuevo.cip() + " (" + nuevo.nombreCompleto() + ").");
                return "redirect:/admin/personal?comisaria=" + nuevo.comisariaId() + "&oficial=" + creado;
            }
            repo.editarOficial(nuevo);
            ra.addFlashAttribute("exito", "Se guardaron los cambios del oficial CIP " + nuevo.cip() + ".");
            return "redirect:/admin/personal?comisaria=" + nuevo.comisariaId() + "&oficial=" + id;
        } catch (AdminException e) {
            return formularioSeguro(u, actual, f, e.getMessage(), m);
        } catch (SQLException e) {
            log.warn("Fallo de base de datos al guardar un oficial (ORA-{})", String.format("%05d", e.getErrorCode()));
            return formularioSeguro(u, actual, f, AdminCatalogosController.MSG_BD, m);
        }
    }

    /** Valida el formulario y las reglas: supervisor de la misma comisaria, caso activos y comisario unico responsable. */
    private Oficial validar(Long id, FormOficial f, Oficial actual, Map<String, String> errores)
            throws SQLException, AdminException {
        String cip = limpio(f.cip());
        if (!cip.matches("[A-Za-z0-9]{1,10}")) errores.put("cip", "El CIP lleva de 1 a 10 letras o números.");
        String nombres = limpio(f.nombres());
        if (nombres.isEmpty() || nombres.length() > 60) errores.put("nombres", "Escriba los nombres (hasta 60 caracteres).");
        String apellidos = limpio(f.apellidos());
        if (apellidos.isEmpty() || apellidos.length() > 60) errores.put("apellidos", "Escriba los apellidos (hasta 60 caracteres).");

        List<Opcion> comisarias = repo.opcionesComisarias();
        List<Item> rangos = repo.catalogo(Catalogo.RANGOS), especialidades = repo.catalogo(Catalogo.ESPECIALIDADES);
        Long comisaria = idDe(f.comisariaId(), comisarias.stream().map(Opcion::id).toList());
        Long rango = idDe(f.rangoId(), rangos.stream().map(Item::id).toList());
        Long especialidad = idDe(f.especialidadId(), especialidades.stream().map(Item::id).toList());
        if (comisaria == null) errores.put("comisariaId", "Elija la comisaría.");
        if (rango == null) errores.put("rangoId", "Elija el rango.");
        if (especialidad == null) errores.put("especialidadId", "Elija la especialidad.");
        String estado = limpio(f.estado());
        if (!estado.equals("ACTIVE") && !estado.equals("INACTIVE")) errores.put("estado", "Elija si está activo o inactivo.");

        Long supervisor = null;
        if (!limpio(f.supervisorId()).isEmpty()) {
            if (comisaria != null) {
                supervisor = idDe(f.supervisorId(), repo.supervisores(comisaria, etiquetas::rango).stream().map(Opcion::id).toList());
            }
            if (supervisor == null) {
                errores.put("supervisorId", "El supervisor debe ser un teniente, capitán o comisario activo de la misma comisaría.");
            } else if (id != null && supervisor.equals(id)) {
                errores.put("supervisorId", "Un oficial no puede ser su propio supervisor.");
                supervisor = null;
            }
        }
        if (!errores.isEmpty()) {
            return null;
        }

        String rangoNombre = rangos.stream().filter(r -> r.id() == rango).findFirst().map(Item::nombre).orElse("");
        // Una comisaria no debe quedarse sin comisario activo por un cambio de rango, estado o comisaria.
        if (actual != null && "COMMANDER".equals(actual.rango()) && "ACTIVE".equals(actual.estado())) {
            boolean sigue = "COMMANDER".equals(rangoNombre) && "ACTIVE".equals(estado) && comisaria == actual.comisariaId();
            if (!sigue && repo.comisariosActivos(actual.comisariaId(), actual.id()) == 0) {
                throw new AdminException(actual.nombreCompleto() + " es el único comisario activo de " + actual.comisaria()
                        + ". Designe primero a otro comisario antes de cambiar su rango, su estado o su comisaría.");
            }
        }
        // Un oficial con casos activos como detective principal no pasa a inactivo.
        if (actual != null && "INACTIVE".equals(estado) && !"INACTIVE".equals(actual.estado()) && actual.casosActivos() > 0) {
            throw new AdminException("No se puede pasar a inactivo a " + actual.nombreCompleto() + ": lleva "
                    + actual.casosActivos() + " casos activos como detective principal. Reasigne o cierre esos casos primero.");
        }
        return new Oficial(id == null ? 0 : id, cip, nombres, apellidos, comisaria, "", rango, rangoNombre, especialidad, "",
                supervisor, null, estado, actual == null ? 0 : actual.casosActivos());
    }

    private String formularioSeguro(SesionUsuario u, Oficial actual, FormOficial f, String aviso, Model m) {
        return formulario(u, actual, f, Map.of(), aviso, m);
    }

    /** Datos del panel lateral al editar: reglas que le afectan hoy. */
    private void contexto(Oficial actual, Model m) throws SQLException {
        m.addAttribute("tope", AnalisisAdmin.TOPE_CASOS);
        if (actual == null) {
            return;
        }
        m.addAttribute("rangoTexto", etiquetas.rango(actual.rango()));
        m.addAttribute("especialidadTexto", etiquetas.especialidad(actual.especialidad()));
        m.addAttribute("supervisorTexto", actual.supervisor() == null || actual.supervisor().isBlank()
                ? "Sin supervisor" : actual.supervisor());
        m.addAttribute("detective", "INVESTIGATION".equals(actual.especialidad()) && !"COMMANDER".equals(actual.rango()));
        m.addAttribute("soloComisario", "COMMANDER".equals(actual.rango()) && "ACTIVE".equals(actual.estado())
                && repo.comisariosActivos(actual.comisariaId(), actual.id()) == 0);
        m.addAttribute("aCargo", nomina.datos().oficiales().stream()
                .filter(o -> o.supervisorId() != null && o.supervisorId() == actual.id()).count());
    }

    private String formulario(SesionUsuario u, Oficial actual, FormOficial f, Map<String, String> errores, String aviso, Model m) {
        m.addAttribute("u", u);
        m.addAttribute("f", f);
        m.addAttribute("actual", actual);
        m.addAttribute("errores", errores);
        m.addAttribute("aviso", aviso);
        try {
            opciones(m);
            Long comisaria = largoSeguro(f.comisariaId());
            m.addAttribute("supervisores", comisaria == null ? List.of() : repo.supervisores(comisaria, etiquetas::rango));
            contexto(actual, m);
        } catch (SQLException e) {
            log.warn("No se pudieron cargar las listas del formulario (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("aviso", AdminCatalogosController.MSG_BD);
            m.addAttribute("comisarias", List.of());
            m.addAttribute("rangos", List.of());
            m.addAttribute("especialidades", List.of());
            m.addAttribute("supervisores", List.of());
        }
        return "admin-oficial-form";
    }

    private void opciones(Model m) throws SQLException {
        m.addAttribute("comisarias", repo.opcionesComisarias());
        List<Opcion> rangos = new ArrayList<>();
        for (Item r : repo.catalogo(Catalogo.RANGOS)) rangos.add(new Opcion(r.id(), etiquetas.rango(r.nombre())));
        List<Opcion> esp = new ArrayList<>();
        for (Item e : repo.catalogo(Catalogo.ESPECIALIDADES)) esp.add(new Opcion(e.id(), etiquetas.especialidad(e.nombre())));
        m.addAttribute("rangos", rangos);
        m.addAttribute("especialidades", esp);
    }

    // ---- utilidades ---------------------------------------------------------------------------------------------------------
    private static String limpio(String s) { return s == null ? "" : s.trim(); }
    private static String nz(String s) { return s == null ? "" : s; }

    private static Long largo(String s) {
        return largoSeguro(s);
    }

    private static Long largoSeguro(String s) {
        try {
            return s == null || s.isBlank() ? null : Long.valueOf(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long idDe(String texto, List<Long> permitidos) {
        Long v = largoSeguro(texto);
        return v != null && permitidos.contains(v) ? v : null;
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
