package pe.edu.unmsm.sigdae.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpSession;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;

/** Mapa del delito (los datos llegan por /analista/api) y reportes del analista. Solo lectura. */
@Controller
public class AnalistaController {

    private static final Logger log = LoggerFactory.getLogger(AnalistaController.class);

    private final Analisis analisis;
    private final ObjectMapper json;

    public AnalistaController(Analisis analisis, ObjectMapper json) {
        this.analisis = analisis;
        this.json = json;
    }

    @GetMapping("/analista")
    public String mapa(HttpSession s, Model m) {
        m.addAttribute("u", s.getAttribute(SesionUsuario.ATRIBUTO));
        try {
            m.addAttribute("anio", analisis.rango(Periodo.ANIO));
            m.addAttribute("noventa", analisis.rango(Periodo.D90));
        } catch (SQLException e) {
            log.warn("No se pudo calcular el periodo del mapa (ORA-{})", String.format("%05d", e.getErrorCode()));
        }
        return "analista-mapa";
    }

    @GetMapping("/analista/reportes")
    public String reportes(@RequestParam(required = false) String periodo,
                           @RequestParam(required = false) String detalle, HttpSession s, Model m) {
        m.addAttribute("u", s.getAttribute(SesionUsuario.ATRIBUTO));
        Periodo p = Periodo.de(periodo);
        // todo el periodo por semana serían más de 150 consultas: solo por mes
        boolean porMes = p == Periodo.TODO || "mes".equals(detalle);
        m.addAttribute("periodo", p);
        m.addAttribute("periodos", Periodo.values());
        m.addAttribute("porMes", porMes);
        try {
            long ini = System.nanoTime();
            Periodo.Rango r = analisis.rango(p);
            Analisis.Variacion total = analisis.variacion(r);
            m.addAttribute("rango", r);
            m.addAttribute("total", total);
            if (total.actual() > 0) {
                llenar(m, r, porMes);
            }
            log.debug("Reportes en {} ms", (System.nanoTime() - ini) / 1_000_000);
        } catch (SQLException e) {
            log.warn("No se pudieron armar los reportes (ORA-{})", String.format("%05d", e.getErrorCode()));
            m.addAttribute("error", InicioController.MSG_BD);
        }
        return "analista-reportes";
    }

    private void llenar(Model m, Periodo.Rango r, boolean porMes) throws SQLException {
        Analisis.Tendencia t = analisis.tendencia(r, porMes);
        List<Analisis.Fila> mods = analisis.modalidades(r);
        List<Analisis.Fila> estados = analisis.estados(r);
        List<Analisis.Sector> sectores = analisis.sectores(r);
        long[] valores = sectores.stream().mapToLong(x -> x.v().actual()).toArray();
        int mitad = Estadistica.concentran(valores, 0.5);
        Analisis.Distribucion dist = Analisis.distribucion(sectores);

        m.addAttribute("tendencia", t);
        m.addAttribute("tendenciaJson", aJson(t));
        m.addAttribute("modalidades", mods);
        m.addAttribute("estados", estados);
        m.addAttribute("estadoMayor", estados.stream().max(Comparator.comparingLong(f -> f.v().actual())).orElse(null));
        m.addAttribute("mitad", mitad);
        m.addAttribute("nSectores", sectores.size());
        m.addAttribute("paretoJson", aJson(Map.of("valores", valores, "mitad", mitad,
                "nombres", sectores.stream().map(Analisis.Sector::nombre).toList())));
        m.addAttribute("distribucion", dist);
        m.addAttribute("histogramaJson", aJson(dist));

        List<Map<String, Object>> series = new java.util.ArrayList<>();
        List<Long> ids = analisis.catalogoModalidades().stream().map(c -> c.id()).toList();
        for (Analisis.Fila f : mods) {
            Map<String, Object> serie = new LinkedHashMap<>();
            serie.put("texto", f.texto());
            serie.put("color", f.color());
            int i = ids.indexOf(f.id());
            // solo los tramos con datos completos: los vacíos del final no son una caída real
            serie.put("valores", t.tramos().stream().map(x -> x.completo() ? x.porModalidad()[i] : null).toList());
            series.add(serie);
        }
        m.addAttribute("evolucionJson", aJson(Map.of("etiquetas", t.tramos().stream().map(Analisis.Tramo::etiqueta).toList(),
                "series", series, "unidad", t.unidad())));
        m.addAttribute("apiladasJson", aJson(Map.of("filas", analisis.modalidadPorEstado(r, mods),
                "series", mods.stream().map(f -> Map.of("texto", f.texto(), "color", f.color())).toList())));

        if (r.hayAnterior()) {
            Comparator<Analisis.Sector> cambio = Comparator.comparingLong(x -> x.v().diferencia());
            m.addAttribute("suben", sectores.stream().filter(x -> x.v().diferencia() > 0).sorted(cambio.reversed()).limit(8).toList());
            m.addAttribute("bajan", sectores.stream().filter(x -> x.v().diferencia() < 0).sorted(cambio).limit(8).toList());
            m.addAttribute("mayorCambio", mods.stream().max(Comparator.comparingLong(f -> Math.abs(f.v().diferencia()))).orElse(null));
        }
    }

    private String aJson(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
