package pe.edu.unmsm.sigdae.web;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Versiona los CSS y JS propios con el hash de su contenido ({@code /css/sigdae.css?v=3fa9c1d2b4}), de modo que el
 * navegador nunca use una copia vieja tras un cambio. Se usa en las plantillas: {@code @{${@assets.url('/css/sigdae.css')}}}.
 */
@Component("assets")
public class Assets {

    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public String url(String ruta) {
        return ruta + "?v=" + cache.computeIfAbsent(ruta, this::hash);
    }

    private String hash(String ruta) {
        try (InputStream in = new ClassPathResource("static" + ruta).getInputStream()) {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(in.readAllBytes())).substring(0, 10);
        } catch (IOException | java.security.NoSuchAlgorithmException e) {
            return "0";   // si no se puede leer, sin version (nunca impide cargar la pagina)
        }
    }
}
