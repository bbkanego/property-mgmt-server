package com.propertymanagement.server.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI documentation setup (springdoc-openapi).
 *
 * The spec itself is generated from the controllers and DTOs at runtime;
 * this bean only adds the document header and a "bearerAuth" security
 * scheme so Swagger UI offers an Authorize button — paste the accessToken
 * returned by POST /api/auth/login and every "Try it out" call is
 * authenticated against the real filter chain.
 *
 * Where the docs live (local profile: port 8081, context path /propmax):
 *   - UI:  http://localhost:8081/propmax/swagger-ui.html
 *          (redirects to /propmax/swagger-ui/index.html)
 *   - Spec: http://localhost:8081/propmax/v3/api-docs
 *
 * Both paths sit outside the /api/** JWT gate (see JwtAuthenticationFilter),
 * so the documentation is browsable without a token. To hide the UI
 * (e.g. in a hardened deployment) set springdoc.swagger-ui.enabled=false.
 */
@Configuration
public class OpenApiConfig {

    /** Name under which the bearer scheme is registered in the spec. */
    private static final String SECURITY_SCHEME_NAME = "bearerAuth";

    @Bean
    public OpenAPI propertyManagementOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Property Management Server API")
                        .version("0.1.0")
                        .description("""
                                REST API for the Property Management app. Endpoints under \
                                /api/** require a JWT bearer token — POST /api/auth/login \
                                issues one — while /api/auth/login and /api/health are \
                                public. Error responses share one contract: {"error": \
                                "<code>", "message": "<detail>"}. Use Authorize below to \
                                paste the accessToken from the login response."""))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT access token from POST /api/auth/login "
                                        + "(the accessToken field of its response).")));
    }
}
