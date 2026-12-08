package pe.edu.unmsm.sigdae.web;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import pe.edu.unmsm.sigdae.admin.Datos.Comisaria;
import pe.edu.unmsm.sigdae.admin.Datos.Oficial;
import pe.edu.unmsm.sigdae.admin.Datos.Pagina;
import pe.edu.unmsm.sigdae.inbox.Etiquetas;

/** Vista «por comisaria» del personal: lista de comisarias con alertas y la ficha de la elegida. */
public final class PersonalComisaria {

    private PersonalComisaria() { }

    static final int TAMANO = 25;

    public record Renglon(long id, String nombre, String division, long total, boolean sinComandante,
                          boolean sinSupervisores) { }

    public record Jefe(Oficial oficial, long aCargo) { }

    public record Grupo(String especialidad, long total, List<Oficial> filas) { }

    public record Detalle(long total, long activos, long inactivos, List<Jefe> comandantes, List<Jefe> supervisores,
                          long personal, long sinSupervisor, List<AnalisisAdmin.Barra> rangos,
                          List<AnalisisAdmin.Barra> especialidades, List<Grupo> grupos, Pagina<Oficial> pag) { }

    private static boolean activo(Oficial o) {
        return "ACTIVE".equals(o.estado());
    }

    private static boolean comandante(Oficial o) {
        return "COMMANDER".equals(o.rango());
    }

    private static boolean supervisor(Oficial o) {
        return "CAPTAIN".equals(o.rango()) || "LIEUTENANT".equals(o.rango());
    }

    /** Valor del selector «Rango» para la tarjeta «Personal»: suboficiales y demas rangos sin mando. */
    static final String BASE = "base";

    static boolean deBase(Oficial o) {
        return !comandante(o) && !supervisor(o);
    }

    private static final Map<String, String> PLURALES = Map.of("COMMANDER", "Comandantes", "CAPTAIN", "Capitanes",
            "LIEUTENANT", "Tenientes", "SERGEANT", "Sargentos", "SUBOFFICER_1", "S1 PNP", "SUBOFFICER_2", "S2 PNP",
            "SUBOFFICER", "Suboficiales");

    static String plural(String codigo, String nombre) {
        return PLURALES.getOrDefault(codigo, nombre);
    }

    /**
     * Encabezado del filtro activo: «Inactivos», «Capitanes», «Inactivos y capitanes», «Capitanes de Patrullaje».
     *
     * @param rango plural del rango, {@link #BASE} o null
     */
    static String titulo(String estado, String rango, String especialidad) {
        String e = "ACTIVE".equals(estado) ? "Activos" : "INACTIVE".equals(estado) ? "Inactivos" : null;
        String r = BASE.equals(rango) ? "Suboficiales y demás rangos" : rango;
        String t = e == null ? r : r == null ? e
                : e + (BASE.equals(rango) ? " de " : " y ") + minuscula(r);
        if (especialidad == null) {
            return t == null ? "" : t;
        }
        return t == null ? especialidad : t + " · " + especialidad;
    }

    private static String minuscula(String s) {
        // las siglas (S1 PNP) no cambian
        return s.length() > 1 && Character.isLowerCase(s.charAt(1)) ? Character.toLowerCase(s.charAt(0)) + s.substring(1) : s;
    }

    public static List<Renglon> renglones(List<Comisaria> comisarias, List<Oficial> oficiales) {
        Map<Long, List<Oficial>> por = oficiales.stream().collect(Collectors.groupingBy(Oficial::comisariaId));
        return comisarias.stream().map(c -> {
            List<Oficial> l = por.getOrDefault(c.id(), List.of());
            return new Renglon(c.id(), c.nombre(), c.division(), l.size(),
                    l.stream().noneMatch(o -> activo(o) && comandante(o)),
                    l.stream().noneMatch(o -> activo(o) && supervisor(o)));
        }).toList();
    }

    /**
     * @param filtro  limita solo el listado; indicadores, organigrama y graficos son de toda la comisaria
     * @param marcado oficial a resaltar: si no se pide pagina (0), se abre la suya
     */
    public static Detalle detalle(long comisaria, List<Oficial> todos, Etiquetas etiquetas, Predicate<Oficial> filtro,
                                  Long marcado, int pagina) {
        List<Oficial> l = todos.stream().filter(o -> o.comisariaId() == comisaria).toList();
        Comparator<Oficial> porRango = Comparator.<Oficial>comparingInt(o -> etiquetas.ordenRango(o.rango()))
                .thenComparing(o -> Nomina.plano(o.apellidos())).thenComparing(o -> Nomina.plano(o.nombres()))
                .thenComparingLong(Oficial::id);
        Map<Long, Long> aCargo = new HashMap<>();
        l.stream().filter(PersonalComisaria::activo).filter(o -> o.supervisorId() != null)
                .forEach(o -> aCargo.merge(o.supervisorId(), 1L, Long::sum));
        List<Jefe> comandantes = l.stream().filter(o -> activo(o) && comandante(o)).sorted(porRango)
                .map(o -> new Jefe(o, aCargo.getOrDefault(o.id(), 0L))).toList();
        List<Jefe> supervisores = l.stream().filter(o -> activo(o) && supervisor(o)).sorted(porRango)
                .map(o -> new Jefe(o, aCargo.getOrDefault(o.id(), 0L))).toList();
        List<Oficial> base = l.stream().filter(o -> activo(o) && deBase(o)).toList();
        long activos = l.stream().filter(PersonalComisaria::activo).count();

        // listado agrupado por especialidad (de la mas numerosa a la menos) y, dentro, por jerarquia
        Map<String, Long> porEspecialidad = l.stream().collect(Collectors.groupingBy(Oficial::especialidad, Collectors.counting()));
        List<Oficial> orden = new ArrayList<>(l.stream().filter(filtro).toList());
        orden.sort(Comparator.<Oficial>comparingLong(o -> -porEspecialidad.get(o.especialidad()))
                .thenComparing(o -> etiquetas.especialidad(o.especialidad())).thenComparing(porRango));
        int paginas = Math.max(1, (orden.size() + TAMANO - 1) / TAMANO);
        // el contador de cada grupo es el del listado filtrado (todas sus paginas), no el de la comisaria
        Map<String, Long> enListado = orden.stream().collect(Collectors.groupingBy(Oficial::especialidad, Collectors.counting()));
        int pedida = pagina;
        for (int i = 0; pagina < 1 && marcado != null && i < orden.size(); i++) {
            if (orden.get(i).id() == marcado) {
                pedida = i / TAMANO + 1;
            }
        }
        int actual = Math.min(Math.max(1, pedida), paginas);
        List<Oficial> aqui = orden.subList((actual - 1) * TAMANO, Math.min(orden.size(), actual * TAMANO));
        Map<String, List<Oficial>> grupos = new LinkedHashMap<>();
        aqui.forEach(o -> grupos.computeIfAbsent(o.especialidad(), k -> new ArrayList<>()).add(o));

        return new Detalle(l.size(), activos, l.size() - activos, comandantes, supervisores, base.size(),
                base.stream().filter(o -> o.supervisorId() == null).count(),
                barras(l, Oficial::rango, etiquetas::rango, "#2B63A6",
                        Comparator.comparingInt(e -> etiquetas.ordenRango(e.getKey()))),
                barras(l, Oficial::especialidad, etiquetas::especialidad, "#B45309",
                        Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey())),
                grupos.entrySet().stream().map(e -> new Grupo(etiquetas.especialidad(e.getKey()),
                        enListado.get(e.getKey()), e.getValue())).toList(),
                new Pagina<>(aqui, orden.size(), actual, TAMANO));
    }

    private static List<AnalisisAdmin.Barra> barras(List<Oficial> l, java.util.function.Function<Oficial, String> clave,
            java.util.function.Function<String, String> nombre, String color, Comparator<Map.Entry<String, Long>> orden) {
        Map<String, Long> cuenta = l.stream().collect(Collectors.groupingBy(clave, Collectors.counting()));
        long max = cuenta.values().stream().mapToLong(Long::longValue).max().orElse(1);
        return cuenta.entrySet().stream().sorted(orden).map(e -> new AnalisisAdmin.Barra(nombre.apply(e.getKey()),
                e.getValue(), AnalisisAdmin.miles(e.getValue()), AnalisisAdmin.porcentaje(e.getValue(), l.size()),
                Math.round(1000.0 * e.getValue() / max) / 10.0, color, null)).toList();
    }
}
