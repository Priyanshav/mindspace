package com.mindspace.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Sets up the generated API documentation served at /swagger-ui.html.
 *
 * <p>The only real work here is declaring the Bearer token scheme, which is
 * what gives Swagger UI an "Authorize" button. Without it you cannot try any
 * protected endpoint from the docs page, which makes the docs much less useful
 * during development.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI mindSpaceOpenApi() {
        final String securitySchemeName = "bearerAuth";

        return new OpenAPI()
                .info(new Info()
                        .title("MindSpace API")
                        .version("0.1.0")
                        .description("""
                                Mental health platform API.

                                Authorization is permission-based, not role-based: every
                                endpoint declares the permission code it requires. Obtain a
                                token from POST /api/auth/login and paste it into Authorize.
                                """))
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName))
                .components(new Components().addSecuritySchemes(securitySchemeName,
                        new SecurityScheme()
                                .name(securitySchemeName)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
