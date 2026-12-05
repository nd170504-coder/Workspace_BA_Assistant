package com.workspaceba.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI workspaceApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Workspace BA Assistant API")
                        .version("v1")
                        .description("""
                                Test authentication in this order:
                                1. Execute GET /api/auth/csrf to obtain a token and browser cookie.
                                2. In Authorize, paste the returned token into csrfToken.
                                3. Register, confirm your email, then login.
                                4. Paste login's accessToken into bearerAuth without the Bearer prefix.
                                Refresh and logout use an HttpOnly cookie managed by the browser.
                                """))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Paste only accessToken from login, without Bearer."))
                        .addSecuritySchemes("csrfToken", new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-XSRF-TOKEN")
                                .description("Paste token from GET /api/auth/csrf. Keep its browser cookie.")));
    }

    @Bean
    public OpenApiCustomizer endpointSecurity() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                if ("/api/auth/csrf".equals(path)) {
                    operation.setSecurity(List.of());
                } else if (path.startsWith("/api/auth/")) {
                    operation.setSecurity(List.of(
                            new SecurityRequirement().addList("csrfToken")));
                } else {
                    operation.setSecurity(List.of(
                            new SecurityRequirement().addList("bearerAuth")));
                }
            }));
        };
    }
}
