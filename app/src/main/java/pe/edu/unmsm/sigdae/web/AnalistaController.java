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
        Analisis.Distribucion dist = Analisis.distribucion(sectores);

        m.addAttribute("tendencia", t);
        m.addAttribute("tendenciaJson", aJson(t));
        m.addAttribute("modalidades", mods);
        m.addAttribute("estados", estados);
        m.addAttribute("estadoMayor", estados.stream().max(Comparator.comparingLong(f -> f.v().actual())).orElse(null));
        top(m, sectores, dist.media());
        m.addAttribute("distribucion", dist);
        m.addAttribute("histogramaJson", aJson(dist));
        evolucion(m, t, mods);

        List<Map<String, Object>> filas = analisis.modalidadPorEstado(r, mods);
        m.addAttribute("tituloComposicion", composicion(filas));
        m.addAttribute("apiladasJson", aJson(Map.of("filas", filas,
                "series", mods.stream().map(f -> Map.of("texto", f.texto(), "color", f.color())).toList())));

        if (r.hayAnterior()) {
            Comparator<Analisis.Sector> cambio = Comparator.comparingLong(x -> x.v().diferencia());
            List<Analisis.Sector> suben = sectores.stream().filter(x -> x.v().diferencia() > 0).sorted(cambio.reversed()).toList();
            List<Analisis.Sector> bajan = sectores.stream().filter(x -> x.v().diferencia() < 0).sorted(cambio).toList();
            m.addAttribute("suben", suben.stream().limit(8).toList());
            m.addAttribute("bajan", bajan.stream().limit(8).toList());
            m.addAttribute("tituloSuben", cambiaron(suben.size(), "sube", "suben"));
            m.addAttribute("tituloBajan", cambiaron(bajan.size(), "baja", "bajan"));
            m.addAttribute("mayorCambio", mods.stream().max(Comparator.comparingLong(f -> Math.abs(f.v().diferencia()))).orElse(null));
        }
    }

    private static String cambiaron(int n, String uno, String varios) {
        return n == 0 ? "Ningún sector " + uno : n == 1 ? "Solo 1 sector " + uno : n + " sectores " + varios;
    }

    /** Los 15 sectores con más denuncias, frente al promedio por sector. */
    private void top(Model m, List<Analisis.Sector> sectores, double media) {
        List<Analisis.Sector> quince = sectores.subList(0, Math.min(15, sectores.size()));
        Analisis.Sector primero = quince.get(0);
        long mayor = primero.v().actual();
        long arriba = sectores.stream().filter(x -> x.v().actual() == mayor).count();
        long pct = media == 0 ? 0 : Math.round((mayor - media) * 100 / media);
        m.addAttribute("tituloTop", pct <= 0 ? "Ningún sector se separa del promedio"
                : arriba == 1 ? primero.nombre() + " supera en " + pct + " % el promedio"
                : arriba + " sectores superan en " + pct + " % el promedio");
        long corte = quince.get(quince.size() - 1).v().actual();
        long conCorte = sectores.stream().filter(x -> x.v().actual() == corte).count();
        boolean fuera = conCorte > quince.stream().filter(x -> x.v().actual() == corte).count();
        m.addAttribute("empateTop", fuera ? conCorte + " sectores empatan con " + corte : null);
        m.addAttribute("topJson", aJson(Map.of("media", media, "periodo", ((Periodo) m.getAttribute("periodo")).codigo(),
                "filas", quince.stream().map(x -> {
                    Map<String, Object> f = new LinkedHashMap<>();
                    f.put("id", x.id());
                    f.put("nombre", x.nombre());
                    f.put("actual", x.v().actual());
                    f.put("antes", x.v().antes());
                    return f;
                }).toList())));
    }

    /** Un mini gráfico por modalidad: mismos tramos (solo los completos) y su propia recta. */
    private void evolucion(Model m, Analisis.Tendencia t, List<Analisis.Fila> mods) throws SQLException {
        List<Analisis.Tramo> completos = t.tramos().stream().filter(Analisis.Tramo::completo).toList();
        List<Long> ids = analisis.catalogoModalidades().stream().map(c -> c.id()).toList();
        List<Map<String, Object>> series = new java.util.ArrayList<>();
        int alza = 0, baja = 0;
        for (Analisis.Fila f : mods) {
            int i = ids.indexOf(f.id());
            double[] y = completos.stream().mapToDouble(x -> x.porModalidad()[i]).toArray();
            Estadistica.Recta recta = Estadistica.regresion(y);
            String sentido = Estadistica.sentido(recta, Estadistica.media(y));
            if ("Al alza".equals(sentido)) alza++;
            if ("A la baja".equals(sentido)) baja++;
            Map<String, Object> serie = new LinkedHashMap<>();
            serie.put("texto", f.texto());
            serie.put("color", f.color());
            serie.put("actual", f.v().actual());
            serie.put("antes", f.v().antes());
            serie.put("sentido", sentido);
            serie.put("recta", recta);
            serie.put("valores", y);
            series.add(serie);
        }
        m.addAttribute("tituloEvolucion", alza == 0 && baja == 0 ? "Las " + mods.size() + " modalidades se mantienen estables"
                : (alza > 0 ? alza + " al alza" : "") + (alza > 0 && baja > 0 ? " y " : "") + (baja > 0 ? baja + " a la baja" : "")
                + " de " + mods.size() + " modalidades");
        m.addAttribute("evolucionJson", aJson(Map.of("unidad", t.unidad(), "series", series,
                "etiquetas", completos.stream().map(Analisis.Tramo::etiqueta).toList())));
    }

    /** Cuántos estados están formados casi solo (90 % o más) por una modalidad. */
    static String composicion(List<Map<String, Object>> filas) {
        long conUna = filas.stream().filter(f -> {
            List<?> v = (List<?>) f.get("valores");
            long suma = v.stream().mapToLong(x -> (Long) x).sum();
            return suma > 0 && v.stream().mapToLong(x -> (Long) x).max().orElse(0) >= 0.9 * suma;
        }).count();
        return conUna == 0 ? "Todos los estados mezclan varias modalidades"
                : conUna + " de " + filas.size() + " estados son casi de una sola modalidad";
    }

    private String aJson(Object o) {
        try {
            return json.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
