package com.omnimemory.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContextApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void returnsPrioritizedScopedMemoriesAndRecentMessages() throws Exception {
        String apiKey = registerUser("ctx_user", "ctx_user@example.com");
        String otherKey = registerUser("ctx_other", "ctx_other@example.com");

        String projectId = createProject(apiKey, "ContextProj");
        String sessionId = createSession(apiKey, projectId, "CHATGPT");
        String convId = createConversation(apiKey, sessionId, "Context Thread");

        appendMessage(apiKey, convId, "USER", "How should we structure modules?");
        appendMessage(apiKey, convId, "ASSISTANT", "Use a modular monolith.");

        // Store GLOBAL, PROJECT, and SESSION memories
        createMemory(apiKey, """
                {"scope":"GLOBAL","category":"PREFERENCE","title":"Tone","content":"Be concise","importance":4}
                """);
        createMemory(apiKey, """
                {"scope":"PROJECT","projectId":"%s","category":"DECISION","title":"Architecture","content":"Modular monolith","importance":5}
                """.formatted(projectId));
        createMemory(apiKey, """
                {"scope":"SESSION","sessionId":"%s","category":"TASK","title":"Current Step","content":"Implement /api/v1/context","importance":3}
                """.formatted(sessionId));

        // Verify assembled context orders SESSION -> PROJECT -> GLOBAL and includes messages
        mockMvc.perform(get("/api/v1/context")
                        .header("X-API-Key", apiKey)
                        .param("sessionId", sessionId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(projectId))
                .andExpect(jsonPath("$.sessionId").value(sessionId))
                .andExpect(jsonPath("$.memories.length()").value(3))
                .andExpect(jsonPath("$.memories[0].scope").value("SESSION"))
                .andExpect(jsonPath("$.memories[1].scope").value("PROJECT"))
                .andExpect(jsonPath("$.memories[2].scope").value("GLOBAL"))
                .andExpect(jsonPath("$.recentMessages.length()").value(2))
                .andExpect(jsonPath("$.formattedContext", Matchers.containsString("Implement /api/v1/context")));

        // Verify another user cannot query this session's context
        mockMvc.perform(get("/api/v1/context")
                        .header("X-API-Key", otherKey)
                        .param("sessionId", sessionId))
                .andExpect(status().isNotFound());
    }

    private String registerUser(String username, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s"}
                                """.formatted(username, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return readField(res, "apiKey");
    }

    private String createProject(String apiKey, String name) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/projects")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn();
        return readField(res, "id");
    }

    private String createSession(String apiKey, String projectId, String platform) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/sessions")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","clientPlatform":"%s"}
                                """.formatted(projectId, platform)))
                .andExpect(status().isCreated())
                .andReturn();
        return readField(res, "id");
    }

    private String createConversation(String apiKey, String sessionId, String title) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/conversations")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sessionId":"%s","title":"%s"}
                                """.formatted(sessionId, title)))
                .andExpect(status().isCreated())
                .andReturn();
        return readField(res, "id");
    }

    private void appendMessage(String apiKey, String convId, String role, String content) throws Exception {
        mockMvc.perform(post("/api/v1/conversations/{id}/messages", convId)
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"%s","content":"%s"}
                                """.formatted(role, content)))
                .andExpect(status().isCreated());
    }

    private void createMemory(String apiKey, String body) throws Exception {
        mockMvc.perform(post("/api/v1/memories")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
    }

    private String readField(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(field).asText();
    }
}
