package co.edu.uis.simon.repositorio.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI documentacion() {
        return new OpenAPI()
                .info(new Info()
                        .title("Prototipo web de seguimiento de videojuegos serios")
                        .version("0.1.0")
                        .description("""
                                Servicios del prototipo web orientado a servicios para la integración de videojuegos \
                                serios y la generación de informes configurables de seguimiento (UIS - Grupo SIMON).

                                * **API de telemetría** (`/api/v1/telemetria`): usada por los videojuegos. \
                                Autenticación con la cabecera `X-API-Key`.
                                * **API web** (`/api/...`): usada por la aplicación React. Autenticación con JWT \
                                obtenido en `/api/auth/login`."""))
                .components(new Components()
                        .addSecuritySchemes("jwt", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"))
                        .addSecuritySchemes("apiKey", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER).name("X-API-Key")));
    }
}
