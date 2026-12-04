package com.omnimemory.common.config;

import com.omnimemory.auth.UserPrincipal;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures OpenAPI 3 specification and Swagger UI authentication metadata.
 */
@Configuration
public class OpenApiConfig {

    private static final String API_KEY_SCHEME = "ApiKeyAuth";

    static {
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(UserPrincipal.class);
    }

    @Bean
    public OpenAPI omniMemoryOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("OmniMemory AI API")
                        .version("v1")
                        .description("Centralized memory and conversation management API for AI platforms and coding agents."))
                .addSecurityItem(new SecurityRequirement().addList(API_KEY_SCHEME))
                .components(new Components()
                        .addSecuritySchemes(API_KEY_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-API-Key")));
    }
}
