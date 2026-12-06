package co.fixgo.dispatch.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Datos generales del contrato OpenAPI 3 que se publica en Swagger UI (RNF-24).
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI dispatchServiceOpenApi() {
        return new OpenAPI().info(new Info()
                .title("FixGo — Dispatch Matchmaking API")
                .version("v1")
                .description("Emparejamiento de urgencias y ofertas por cercanía a los profesionales (RF3.5, RF3.6)."));
    }
}
