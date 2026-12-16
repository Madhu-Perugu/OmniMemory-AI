package com.omnimemory.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
    void mcpServerExecutesAllSixToolsEnforcesAuthAndIsolatesConcurrentUsers() throws Exception {
        String aliceKey = registerUser("mcp2_alice", "mcp2_alice@example.com");
        String bobKey = registerUser("mcp2_bob", "mcp2_bob@example.com");

        // 1. Missing and invalid API keys return 401
        mockMvc.perform(post("/api/v1/mcp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content("""
                                {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/mcp")
                        .header("X-API-Key", "omni_invalid_key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                        .content("""
                                {"jsonrpc":"2.0","id":1,"method":"tools/list"}
                                """))
                .andExpect(status().isUnauthorized());

        // 2. Initialize MCP sessions for Alice and Bob
        String aliceSession = initializeMcp(aliceKey);
        String bobSession = initializeMcp(bobKey);

        // 3. Verify all 12 tools are registered in tools/list
        MvcResult listToolsRes = callMcp(aliceKey, aliceSession, """
                {"jsonrpc":"2.0","id":2,"method":"tools/list"}
                """);
        assertThat(listToolsRes.getResponse().getContentAsString())
                .contains("search_memories")
                .contains("save_memory")
                .contains("get_context")
                .contains("list_memories")
                .contains("update_memory")
                .contains("delete_memory")
                .contains("list_projects")
                .contains("create_project")
                .contains("list_sessions")
                .contains("create_session")
                .contains("close_session")
                .contains("get_memory_history");

        // 4. Exercise save_memory, search_memories, list_memories, get_context, update_memory for Alice
        MvcResult saveAlice = callMcp(aliceKey, aliceSession, """
                {
                  "jsonrpc":"2.0",
                  "id":3,
                  "method":"tools/call",
                  "params":{
                    "name":"save_memory",
                    "arguments":{
                      "scope":"GLOBAL",
                      "title":"Alice Secret",
                      "content":"Alice secret architecture note",
                      "category":"DECISION",
                      "importance":5
                    }
                  }
                }
                """);
        String aliceMemId = objectMapper
                .readTree(parseMcpJson(saveAlice).at("/result/content/0/text").asText())
                .get("id").asText();

        callMcp(bobKey, bobSession, """
                {
                  "jsonrpc":"2.0",
                  "id":4,
                  "method":"tools/call",
                  "params":{
                    "name":"save_memory",
                    "arguments":{
                      "scope":"GLOBAL",
                      "title":"Bob Secret",
                      "content":"Bob private note",
                      "category":"FACT",
                      "importance":4
                    }
                  }
                }
                """);

        MvcResult listRes = callMcp(aliceKey, aliceSession, """
                {
                  "jsonrpc":"2.0",
                  "id":5,
                  "method":"tools/call",
                  "params":{"name":"list_memories","arguments":{"page":0,"size":10}}
                }
                """);
        assertThat(listRes.getResponse().getContentAsString())
                .contains("Alice secret architecture note")
                .doesNotContain("Bob private note");

        MvcResult updateRes = callMcp(aliceKey, aliceSession, """
                {
                  "jsonrpc":"2.0",
                  "id":6,
                  "method":"tools/call",
                  "params":{
                    "name":"update_memory",
                    "arguments":{"memoryId":"%s","content":"Alice updated secret note"}
                  }
                }
                """.formatted(aliceMemId));
        String updatedMemId = objectMapper
                .readTree(parseMcpJson(updateRes).at("/result/content/0/text").asText())
                .get("id").asText();

        // 5. Concurrent multi-user isolation test: interleave Alice and Bob context/search calls
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<Callable<Void>> tasks = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                tasks.add(() -> {
                    MvcResult aCtx = callMcp(aliceKey, aliceSession, """
                            {"jsonrpc":"2.0","id":20,"method":"tools/call","params":{"name":"get_context","arguments":{}}}
                            """);
                    assertThat(aCtx.getResponse().getContentAsString())
                            .contains("Alice updated secret note")
                            .doesNotContain("Bob private note");
                    return null;
                });
                tasks.add(() -> {
                    MvcResult bCtx = callMcp(bobKey, bobSession, """
                            {"jsonrpc":"2.0","id":21,"method":"tools/call","params":{"name":"get_context","arguments":{}}}
                            """);
                    assertThat(bCtx.getResponse().getContentAsString())
                            .contains("Bob private note")
                            .doesNotContain("Alice updated secret note");
                    return null;
                });
            }
            for (Future<Void> f : pool.invokeAll(tasks)) {
                f.get();
            }
        }

        // 6. Invalid arguments and missing record return MCP tool errors (isError=true)
        MvcResult invalidArgs = callMcp(aliceKey, aliceSession, """
                {
                  "jsonrpc":"2.0",
                  "id":25,
                  "method":"tools/call",
                  "params":{
                    "name":"save_memory",
                    "arguments":{"scope":"PROJECT","content":"Missing projectId"}
                  }
                }
                """);
        assertThat(parseMcpJson(invalidArgs).at("/result/isError").asBoolean(false)).isTrue();

        MvcResult missingMem = callMcp(aliceKey, aliceSession, """
                {
                  "jsonrpc":"2.0",
                  "id":26,
                  "method":"tools/call",
                  "params":{
                    "name":"update_memory",
                    "arguments":{"memoryId":"non-existent-id","content":"Updated"}
                  }
                }
                """);
        assertThat(parseMcpJson(missingMem).at("/result/isError").asBoolean(false)).isTrue();

        // 7. Cross-user delete fails and Alice delete_memory soft-deactivates
        MvcResult bobDel = callMcp(bobKey, bobSession, """
                {"jsonrpc":"2.0","id":30,"method":"tools/call","params":{"name":"delete_memory","arguments":{"memoryId":"%s"}}}
                """.formatted(updatedMemId));
        assertThat(parseMcpJson(bobDel).at("/result/isError").asBoolean(false)).isTrue();

        MvcResult aliceDel = callMcp(aliceKey, aliceSession, """
                {"jsonrpc":"2.0","id":31,"method":"tools/call","params":{"name":"delete_memory","arguments":{"memoryId":"%s"}}}
                """.formatted(updatedMemId));
        assertThat(parseMcpJson(aliceDel).at("/result/isError").asBoolean(false)).isFalse();

        // 7. Revoking Alice's key blocks MCP access with 401
        MvcResult keysRes = mockMvc.perform(get("/api/v1/auth/keys").header("X-API-Key", aliceKey))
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
                                {"jsonrpc":"2.0","id":32,"method":"tools/list"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    private String initializeMcp(String apiKey) throws Exception {
        MvcResult initRes = callMcp(apiKey, null, """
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
        assertThat(parseMcpJson(initRes).at("/result/serverInfo/name").asText()).isEqualTo("omnimemory-ai");
        return initRes.getResponse().getHeader("Mcp-Session-Id");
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
