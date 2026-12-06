package pe.edu.unmsm.sigdae.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import pe.edu.unmsm.sigdae.auth.AuthInterceptor;
import pe.edu.unmsm.sigdae.auth.Rol;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        String[] rutas = new String[Rol.values().length + 2];
        int i = 0;
        for (Rol r : Rol.values()) {
            rutas[i++] = r.ruta() + "/**";
        }
        rutas[i++] = "/";
        rutas[i] = "/logout";
        registry.addInterceptor(new AuthInterceptor()).addPathPatterns(rutas);
    }
}
