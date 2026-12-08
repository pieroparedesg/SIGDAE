package pe.edu.unmsm.sigdae.web;

import java.util.Map;
import org.springframework.stereotype.Component;
import pe.edu.unmsm.sigdae.auth.SesionUsuario;

/**
 * Ilustracion del saludo segun la persona. RESPALDO PROVISIONAL: la base no guarda el sexo del oficial
 * ({@code officer} no tiene esa columna), asi que se asigna por cuenta de demostracion. Una cuenta que no este
 * aqui no recibe retrato (se muestra el emblema), para no adivinarlo por el nombre.
 */
@Component("retratos")
public class Retratos {

    /** {@code ruta} bajo static/ y texto alternativo. */
    public record Retrato(String ruta, String alt) { }

    private static final Retrato MUJER = new Retrato("/img/retratos/oficial_mujer.svg",
            "Ilustración de una oficial de la Policía Nacional del Perú");
    private static final Retrato HOMBRE = new Retrato("/img/retratos/oficial_hombre.svg",
            "Ilustración de un oficial de la Policía Nacional del Perú");

    private static final Map<String, Retrato> POR_CUENTA = Map.of(
            "mesa01", MUJER, "comisario01", HOMBRE, "detective01", HOMBRE, "analista01", MUJER, "admin01", HOMBRE);

    public Retrato de(SesionUsuario u) {
        return u == null ? null : POR_CUENTA.get(u.usuario());
    }
}
