package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;
import pe.edu.unmsm.sigdae.inbox.FormDenuncia;
import pe.edu.unmsm.sigdae.inbox.Opcion;
import pe.edu.unmsm.sigdae.inbox.RegistroException;
import pe.edu.unmsm.sigdae.inbox.RegistroRepository;
import pe.edu.unmsm.sigdae.inbox.SectorRef;
import pe.edu.unmsm.sigdae.inbox.ValidadorDenuncia;

/** Formulario «Registrar denuncia» de la mesa de denuncias. */
@Controller
public class RegistroMesaController {

    private static final Logger log = LoggerFactory.getLogger(RegistroMesaController.class);
    static final String MSG_BD = "No se pudo registrar la denuncia en este momento. No se guardó nada: intente nuevamente o comuníquese con la Mesa de ayuda de TI (anexo 4120).";

    private final RegistroRepository repo;
    private final pe.edu.unmsm.sigdae.inbox.UiQueryRepository uiq;
    private final com.fasterxml.jackson.databind.ObjectMapper json;

    public RegistroMesaController(RegistroRepository repo, pe.edu.unmsm.sigdae.inbox.UiQueryRepository uiq,
                                  com.fasterxml.jackson.databind.ObjectMapper json) {
        this.repo = repo;
        this.uiq = uiq;
        this.json = json;
    }

    @GetMapping("/mesa/registrar")
    public String formulario(HttpSession s, Model m) {
        return mostrar(sesion(s), FormDenuncia.vacio(), Map.of(), null, m);
    }

    @PostMapping("/mesa/registrar")
    public String registrar(HttpSession s, Model m, @ModelAttribute FormDenuncia f, RedirectAttributes ra) {
        SesionUsuario u = sesion(s);
        try {
            List<Opcion> modalidades = repo.modalidades(u.rol());
            List<Opcion> monedas = repo.monedas(u.rol());
            List<SectorRef> sectores = repo.sectores(u.rol(), u.oficialId());
            ValidadorDenuncia.Resultado v = ValidadorDenuncia.validar(f, modalidades, monedas, sectores,
                    LocalDateTime.now(ValidadorDenuncia.LIMA));
            if (!v.ok()) {
                return mostrar(u, f, v.errores(), "Revise los campos marcados.", m);
            }
            RegistroRepository.Resultado r = repo.registrar(u.rol(), u.oficialId(), v.denuncia());
            String msg = "La denuncia N.° " + r.id() + "-" + LocalDateTime.now(ValidadorDenuncia.LIMA).getYear()
                    + " quedó registrada en estado «Registrada».";
            if (r.denuncianteReutilizado()) {
                msg += " Se usó el denunciante ya registrado con ese DNI.";
            }
            ra.addFlashAttribute("exito", msg);
            return "redirect:/mesa?estado=REGISTERED";
        } catch (RegistroException e) {
            return mostrar(u, f, Map.of(), e.getMessage(), m);
        } catch (SQLException e) {
            log.warn("Fallo al preparar o registrar la denuncia (ORA-{})", String.format("%05d", e.getErrorCode()));
            return mostrar(u, f, Map.of(), MSG_BD, m);
        }
    }

    private String mostrar(SesionUsuario u, FormDenuncia f, Map<String, String> errores, String aviso, Model m) {
        m.addAttribute("u", u);
        m.addAttribute("f", f);
        m.addAttribute("errores", errores);
        m.addAttribute("aviso", aviso);
        m.addAttribute("frecuencias", Etiquetas.FRECUENCIAS);
        m.addAttribute("canales", Etiquetas.CANALES);
        m.addAttribute("maxFecha", LocalDateTime.now(ValidadorDenuncia.LIMA).withSecond(0).withNano(0).toString());
        try {
            m.addAttribute("modalidades", repo.modalidades(u.rol()));
            m.addAttribute("monedas", repo.monedas(u.rol()));
            m.addAttribute("sectores", repo.sectores(u.rol(), u.oficialId()));
            // Poligonos de los sectores de la comisaria para el mapa donde se marca el lugar del hecho.
            List<Map<String, Object>> geo = new java.util.ArrayList<>();
            for (pe.edu.unmsm.sigdae.inbox.UiQueryRepository.SectorGeo g : uiq.sectoresGeoJson(u.rol(), u.oficialId())) {
                geo.add(Map.of("id", g.id(), "nombre", g.nombre(), "geojson", g.geojson() == null ? "" : g.geojson()));
            }
            m.addAttribute("sectoresJson", json.writeValueAsString(geo));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            m.addAttribute("sectoresJson", "[]");
        } catch (SQLException e) {
            log.warn("No se pudieron cargar las listas del formulario (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("aviso", MSG_BD);
            m.addAttribute("modalidades", List.of());
            m.addAttribute("monedas", List.of());
            m.addAttribute("sectores", List.of());
        }
        return "registro-mesa";
    }

    private static SesionUsuario sesion(HttpSession s) {
        return (SesionUsuario) s.getAttribute(SesionUsuario.ATRIBUTO);
    }
}
