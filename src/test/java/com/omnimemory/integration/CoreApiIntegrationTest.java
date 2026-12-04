package com.omnimemory.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CoreApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void endToEndWorkflowAndStrictUserIsolation() throws Exception {
        String aliceKey = registerUser("alice_e2e", "alice_e2e@example.com");
        String bobKey = registerUser("bob_e2e", "bob_e2e@example.com");

        // Create project
        MvcResult projectRes = mockMvc.perform(post("/api/v1/projects")
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"OmniMemory","description":"Central AI memory"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("OmniMemory"))
                .andReturn();
        String projectId = readField(projectRes, "id");

        // Start session
        MvcResult sessionRes = mockMvc.perform(post("/api/v1/sessions")
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","clientPlatform":"CLAUDE"}
                                """.formatted(projectId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn();
        String sessionId = readField(sessionRes, "id");

        // Create conversation and append ordered messages
        MvcResult convRes = mockMvc.perform(post("/api/v1/conversations")
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sessionId":"%s","title":"Design Session"}
                                """.formatted(sessionId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.projectId").value(projectId))
                .andReturn();
        String convId = readField(convRes, "id");

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", convId)
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"USER","content":"Use SQLite for MVP"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sequenceNumber").value(1));

        mockMvc.perform(post("/api/v1/conversations/{id}/messages", convId)
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"ASSISTANT","content":"Agreed, SQLite configured."}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sequenceNumber").value(2));

        // Store memory and search
        MvcResult memRes = mockMvc.perform(post("/api/v1/memories")
                        .header("X-API-Key", aliceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope":"PROJECT",
                                  "projectId":"%s",
                                  "sourceConversationId":"%s",
                                  "category":"DECISION",
                                  "title":"Database Choice",
                                  "content":"Use SQLite with Spring Data JPA",
                                  "tags":"db,sqlite",
                                  "importance":5
                                }
                                """.formatted(projectId, convId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.importance").value(5))
                .andReturn();
        String memoryId = readField(memRes, "id");

        mockMvc.perform(get("/api/v1/memories")
                        .header("X-API-Key", aliceKey)
                        .param("query", "sqlite"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // Bob cannot access Alice's project, conversation, or memory
        mockMvc.perform(get("/api/v1/projects/{id}", projectId).header("X-API-Key", bobKey))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/conversations/{id}/messages", convId).header("X-API-Key", bobKey))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/memories/{id}", memoryId).header("X-API-Key", bobKey))
                .andExpect(status().isNotFound());

        // Close session and deactivate memory
        mockMvc.perform(post("/api/v1/sessions/{id}/close", sessionId).header("X-API-Key", aliceKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.endedAt").isNotEmpty());

        mockMvc.perform(delete("/api/v1/memories/{id}", memoryId).header("X-API-Key", aliceKey))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/memories").header("X-API-Key", aliceKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        assertThat(memoryId).isNotBlank();
    }

    private String registerUser(String username, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","email":"%s"}
                                """.formatted(username, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return readField(result, "apiKey");
    }

    private String readField(MvcResult result, String fieldName) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(fieldName).asText();
    }
}
