package pe.edu.unmsm.sigdae.web;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Traduce al mostrar los textos en ingles que trajo la carga de datos (direcciones y descripciones de las denuncias),
 * con reglas de reemplazo y sin tocar la base. Los textos escritos por los usuarios no coinciden con ninguna regla.
 */
@Component("textos")
public class Textos {

    private record Regla(Pattern patron, String reemplazo) { }

    private static final List<Regla> REGLAS = List.of(
            new Regla(Pattern.compile("^Extortion demand reported by the victim, case (\\d+)$"),
                    "Exigencia de extorsión reportada por la víctima, caso $1"),
            new Regla(Pattern.compile("^Suspicious call reported near (.*)$"), "Llamada sospechosa reportada cerca de $1"),
            new Regla(Pattern.compile("\\bAv\\. Example\\b"), "Av. Ejemplo"),
            new Regla(Pattern.compile(", block (\\d+)\\b"), ", Mz. $1"),
            new Regla(Pattern.compile("\\bblock (\\d+)\\b"), "Mz. $1"));

    /** Aplica las reglas de reemplazo; un texto sin coincidencias queda igual. */
    public String traducir(String texto) {
        if (texto == null) {
            return null;
        }
        String r = texto;
        for (Regla g : REGLAS) {
            r = g.patron().matcher(r).replaceAll(g.reemplazo());
        }
        return r;
    }

    public String direccion(String texto) { return traducir(texto); }

    public String descripcion(String texto) { return traducir(texto); }
}
