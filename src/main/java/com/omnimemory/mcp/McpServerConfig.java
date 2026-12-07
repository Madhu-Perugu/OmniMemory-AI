package com.omnimemory.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.omnimemory.auth.ApiKeyAuthFilter;
import com.omnimemory.auth.UserPrincipal;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.WebMvcStreamableServerTransportProvider;
import java.util.Map;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures the Streamable HTTP MCP transport with framework-supported
 * {@link McpTransportContext} principal extraction and registers OmniMemory's MCP tools.
 */
@Configuration
public class McpServerConfig {

    public static final String USER_PRINCIPAL_KEY = "userPrincipal";

    @Bean
    @ConditionalOnProperty(name = "spring.ai.mcp.server.stdio", havingValue = "false", matchIfMissing = true)
    public WebMvcStreamableServerTransportProvider webMvcStreamableServerTransportProvider(
            ObjectMapper objectMapper,
            McpServerStreamableHttpProperties properties) {
        return WebMvcStreamableServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(objectMapper))
                .mcpEndpoint(properties.getMcpEndpoint())
                .disallowDelete(properties.isDisallowDelete())
                .keepAliveInterval(properties.getKeepAliveInterval())
                .contextExtractor(request -> request.attribute(ApiKeyAuthFilter.AUTHENTICATED_USER_ATTR)
                        .filter(UserPrincipal.class::isInstance)
                        .map(UserPrincipal.class::cast)
                        .map(principal -> McpTransportContext.create(Map.of(USER_PRINCIPAL_KEY, principal)))
                        .orElse(McpTransportContext.EMPTY))
                .build();
    }

    @Bean
    public ToolCallbackProvider omniMemoryToolCallbackProvider(OmniMemoryMcpTools tools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(tools)
                .build();
    }
}
