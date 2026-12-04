package com.omnimemory.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class McpServerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void mcpServerRequiresApiKeyAndEnforcesUserIsolationAcrossTools() throws Exception {
        String aliceKey = registerUser("mcp_alice", "mcp_alice@example.com");
        String bobKey = registerUser("mcp_bob", "mcp_bob@example.com");

        // 1. Unauthenticated MCP request is rejected with 401
        mockMvc.perform(post("/api/v1/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content("""
                                {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                                """))
                .andExpect(status().isUnauthorized());

        // 2. Initialize MCP session
        MvcResult initRes = callMcp(aliceKey, null, """
                {
                  "jsonrpc":"2.0",
                  "id":1,
                  "method":"initialize",
                  "params":{
                    "protocolVersion":"2025-03-26",
                    "capabilities":{},
                    "clientInfo":{"name":"test-client","version":"1.0.0"}
                  }
                }
                """);
        String mcpSessionId = initRes.getResponse().getHeader("Mcp-Session-Id");
        JsonNode initJson = parseMcpJson(initRes);
        assertThat(initJson.at("/result/serverInfo/name").asText()).isEqualTo("omnimemory-ai");

        // 3. Discover tools
        MvcResult listToolsRes = callMcp(aliceKey, mcpSessionId, """
                {"jsonrpc":"2.0","id":2,"method":"tools/list"}
                """);
        String toolsBody = listToolsRes.getResponse().getContentAsString();
        assertThat(toolsBody)
                .contains("search_memories")
                .contains("save_memory")
                .contains("get_context")
                .contains("list_memories")
                .contains("update_memory")
                .contains("delete_memory");

        // 4. Call save_memory for Alice
        MvcResult saveRes = callMcp(aliceKey, mcpSessionId, """
                {
                  "jsonrpc":"2.0",
                  "id":3,
                  "method":"tools/call",
                  "params":{
                    "name":"save_memory",
                    "arguments":{
                      "scope":"GLOBAL",
                      "title":"MCP Rule",
                      "content":"Always use constructor injection in Spring.",
                      "category":"PREFERENCE",
                      "importance":5
                    }
                  }
                }
                """);
        JsonNode saveJson = parseMcpJson(saveRes);
        assertThat(saveJson.at("/result/isError").asBoolean(false)).isFalse();
        String savedText = saveJson.at("/result/content/0/text").asText();
        String memoryId = objectMapper.readTree(savedText).get("id").asText();

        // 5. Call search_memories & get_context for Alice
        MvcResult searchRes = callMcp(aliceKey, mcpSessionId, """
                {
                  "jsonrpc":"2.0",
                  "id":4,
                  "method":"tools/call",
                  "params":{
                    "name":"search_memories",
                    "arguments":{"query":"constructor"}
                  }
                }
                """);
        assertThat(searchRes.getResponse().getContentAsString()).contains(memoryId);

        MvcResult ctxRes = callMcp(aliceKey, mcpSessionId, """
                {
                  "jsonrpc":"2.0",
                  "id":5,
                  "method":"tools/call",
                  "params":{
                    "name":"get_context",
                    "arguments":{"query":"constructor"}
                  }
                }
                """);
        assertThat(ctxRes.getResponse().getContentAsString()).contains("Always use constructor injection in Spring.");

        // 6. Cross-user isolation: Bob initializes and tries to delete Alice's memory
        MvcResult bobInit = callMcp(bobKey, null, """
                {
                  "jsonrpc":"2.0",
                  "id":10,
                  "method":"initialize",
                  "params":{
                    "protocolVersion":"2025-03-26",
                    "capabilities":{},
                    "clientInfo":{"name":"bob-client","version":"1.0.0"}
                  }
                }
                """);
        String bobSessionId = bobInit.getResponse().getHeader("Mcp-Session-Id");
        MvcResult bobDelete = callMcp(bobKey, bobSessionId, """
                {
                  "jsonrpc":"2.0",
                  "id":11,
                  "method":"tools/call",
                  "params":{
                    "name":"delete_memory",
                    "arguments":{"memoryId":"%s"}
                  }
                }
                """.formatted(memoryId));
        JsonNode bobDeleteJson = parseMcpJson(bobDelete);
        assertThat(bobDeleteJson.at("/result/isError").asBoolean(false)).isTrue();

        // 7. Revoking Alice's key immediately blocks MCP requests
        MvcResult keysRes = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/auth/keys")
                        .header("X-API-Key", aliceKey))
                .andExpect(status().isOk())
                .andReturn();
        String aliceKeyId = objectMapper.readTree(keysRes.getResponse().getContentAsString()).get(0).get("id").asText();
        mockMvc.perform(delete("/api/v1/auth/keys/{id}", aliceKeyId).header("X-API-Key", aliceKey))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/mcp")
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content("""
                                {"jsonrpc":"2.0","id":12,"method":"tools/list"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    private MvcResult callMcp(String apiKey, String mcpSessionId, String jsonRpcBody) throws Exception {
        MockHttpServletRequestBuilder req = post("/api/v1/mcp")
                .header("X-API-Key", apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .content(jsonRpcBody);
        if (mcpSessionId != null && !mcpSessionId.isBlank()) {
            req.header("Mcp-Session-Id", mcpSessionId);
        }
        return mockMvc.perform(req)
                .andExpect(status().isOk())
                .andReturn();
    }

    private JsonNode parseMcpJson(MvcResult result) throws Exception {
        String raw = result.getResponse().getContentAsString().trim();
        if (raw.startsWith("data:") || raw.contains("\ndata:")) {
            for (String line : raw.split("\\R")) {
                if (line.startsWith("data:")) {
                    String payload = line.substring(5).trim();
                    if (!payload.isEmpty()) {
                        return objectMapper.readTree(payload);
                    }
                }
            }
        }
        return objectMapper.readTree(raw);
    }

    private String registerUser(String username, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s"}
                                """.formatted(username, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("apiKey").asText();
    }
}
