package com.spylens.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI spylensOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SpyLens API")
                        .description("""
                                API de veille concurrentielle e-commerce.
                                
                                **Authentification** : obtenez un token JWT via `POST /auth/login`,
                                puis cliquez sur **Authorize** et collez le token.
                                """)
                        .version("0.1.0")
                        .contact(new Contact()
                                .name("SpyLens")
                                .email("contact@spylens.dev")))
                .addSecurityItem(new SecurityRequirement().addList(SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SCHEME_NAME, new SecurityScheme()
                                .name(SCHEME_NAME)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Collez ici le token JWT obtenu via POST /auth/login")));
    }
}
