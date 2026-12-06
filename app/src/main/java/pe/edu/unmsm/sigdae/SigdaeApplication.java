package pe.edu.unmsm.sigdae;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

// Sin DataSource automatico: cada rol (usuario Oracle) tendra el suyo (paso 4).
@ConfigurationPropertiesScan
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class SigdaeApplication {
    public static void main(String[] args) {
        SpringApplication.run(SigdaeApplication.class, args);
    }
}
