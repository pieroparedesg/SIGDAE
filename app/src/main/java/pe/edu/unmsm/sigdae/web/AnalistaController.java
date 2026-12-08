package pe.edu.unmsm.sigdae.web;

import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;

/** Mapa del delito (los datos llegan por /analista/api) y reportes del analista. Solo lectura. */
@Controller
public class AnalistaController {

    private static final Logger log = LoggerFactory.getLogger(AnalistaController.class);

    private final IndicadoresAnalista indicadores;

    public AnalistaController(IndicadoresAnalista indicadores) {
        this.indicadores = indicadores;
    }

    @GetMapping("/analista/reportes")
    public String reportes(HttpSession s, Model m) {
        m.addAttribute("u", s.getAttribute(SesionUsuario.ATRIBUTO));
        try {
            var mods = indicadores.porModalidad();
            var serie = indicadores.semanas();
            m.addAttribute("porModalidad", mods);
            m.addAttribute("porEstado", indicadores.porEstado());
            m.addAttribute("totalGeneral", mods.stream().mapToLong(IndicadoresAnalista.Parte::total).sum());
            m.addAttribute("ranking", indicadores.ranking(10));
            m.addAttribute("serie", serie.stream().map(String::valueOf).collect(Collectors.joining(",")));
            m.addAttribute("totalSemanas", serie.stream().mapToLong(Long::longValue).sum());
            m.addAttribute("rangoActual", IndicadoresAnalista.rango(IndicadoresAnalista.desde(), IndicadoresAnalista.hoy()));
        } catch (SQLException e) {
            log.warn("No se pudieron armar los reportes (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", InicioController.MSG_BD);
        }
        return "analista-reportes";
    }

    @GetMapping("/analista")
    public String mapa(HttpSession s, Model m) {
        m.addAttribute("u", s.getAttribute(SesionUsuario.ATRIBUTO));
        return "analista-mapa";
    }
}
