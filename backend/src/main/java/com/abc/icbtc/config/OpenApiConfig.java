package com.abc.icbtc.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI documentation. The spec is served at
 * {@code /v3/api-docs} and the Swagger UI at {@code /swagger-ui.html};
 * both are public (see {@code SecurityConfig}) because the spec describes
 * the API surface, not data — every endpoint still requires its JWT.
 * The bearer scheme documents the {@code Authorization: Bearer <token>}
 * header the live API expects.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI icbtcOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("ICBTC — Intelligent Core Banking Transformation Copilot API")
                        .version("0.1.0-SNAPSHOT")
                        .description("REST API for ABC Bank's legacy core-banking "
                                + "modernization copilot: banking domain, 9 AI agents, "
                                + "knowledge assistant (RAG), orchestration, approvals, "
                                + "data migration, schema comparison and code templates. "
                                + "Demo data is synthetic; AI answers from the default "
                                + "provider are labelled demo/mock."))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT from POST /api/v1/auth/login "
                                        + "as *@abcbank.demo with the ICBTC_DEMO_PASSWORD value.")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
