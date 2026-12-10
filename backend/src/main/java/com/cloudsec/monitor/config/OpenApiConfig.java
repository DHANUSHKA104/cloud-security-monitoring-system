package com.cloudsec.monitor.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;
import java.util.List;
import java.util.Set;

@Configuration
public class OpenApiConfig {

    private static final String BEARER_AUTH = "bearerAuth";
    private static final String AGENT_KEY_AUTH = "agentKeyAuth";
    private static final String SIM_KEY_AUTH = "simKeyAuth";

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/auth/signup",
            "/api/auth/login",
            "/api/auth/reset-password",
            "/api/auth/mfa/verify",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/actuator/health"
    );

    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("CloudSec Monitor API")
                        .version("1.1.0")
                        .description("Cloud Security Monitoring System with Incident Management Assistance"))
                .servers(List.of(
                        new Server().url("http://localhost:8080").description("Local development")
                ))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH))
                .components(new Components()
                        .addSecuritySchemes(BEARER_AUTH,
                                new SecurityScheme()
                                        .name(BEARER_AUTH)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT"))
                        .addSecuritySchemes(AGENT_KEY_AUTH,
                                new SecurityScheme()
                                        .name("X-Agent-Key")
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .description("Host telemetry agent shared key"))
                        .addSecuritySchemes(SIM_KEY_AUTH,
                                new SecurityScheme()
                                        .name("X-Sim-Key")
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .description("Simulation endpoint key")));
    }

    @Bean
    public OpenApiCustomizer endpointSecurityCustomizer() {
        return openApi -> {
            if (openApi.getPaths() == null) return;
            openApi.getPaths().forEach((path, pathItem) -> {
                if (PUBLIC_PATHS.contains(path)) {
                    pathItem.readOperations().forEach(op -> op.setSecurity(Collections.emptyList()));
                } else if (path.startsWith("/api/sim") || path.startsWith("/api/demo")) {
                    pathItem.readOperations().forEach(op ->
                            op.setSecurity(List.of(new SecurityRequirement().addList(SIM_KEY_AUTH))));
                } else if (path.equals("/api/events")
                        || path.equals("/api/events/bulk")
                        || path.startsWith("/api/agents")
                        || (path.startsWith("/api/assets/") && path.endsWith("/packages") && pathItem.getPost() != null)) {
                    if (pathItem.getPost() != null) {
                        pathItem.getPost().setSecurity(List.of(new SecurityRequirement().addList(AGENT_KEY_AUTH)));
                    }
                }
            });
        };
    }
}
