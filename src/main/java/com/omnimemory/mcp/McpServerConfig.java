package com.omnimemory.mcp;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers OmniMemory's MCP tools with the Spring AI MCP Server.
 */
@Configuration
public class McpServerConfig {

    @Bean
    public ToolCallbackProvider omniMemoryToolCallbackProvider(OmniMemoryMcpTools tools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(tools)
                .build();
    }
}
