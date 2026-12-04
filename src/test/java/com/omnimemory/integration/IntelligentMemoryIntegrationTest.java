package com.omnimemory.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.omnimemory.memory.Memory;
import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryRepository;
import com.omnimemory.memory.MemoryScope;
import com.omnimemory.user.User;
import com.omnimemory.user.UserRepository;
import java.time.Instant;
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
class IntelligentMemoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemoryRepository memoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void supportsDeduplicationVersioningConflictDetectionExpirationAndContextBudget() throws Exception {
        MvcResult userRes = mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"intel_alice","email":"intel_alice@example.com"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String userId = readField(userRes, "id");
        String apiKey = readField(userRes, "apiKey");

        String projectId = readField(mockMvc.perform(post("/api/v1/projects")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"IntelProj","description":"Intelligent memory"}
                                """))
                .andExpect(status().isCreated())
                .andReturn(), "id");

        String convId = readField(mockMvc.perform(post("/api/v1/conversations")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"projectId":"%s","title":"Memory Provenance"}
                                """.formatted(projectId)))
                .andExpect(status().isCreated())
                .andReturn(), "id");

        String msgId = readField(mockMvc.perform(post("/api/v1/conversations/{id}/messages", convId)
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"USER","content":"Use PostgreSQL later, SQLite for MVP."}
                                """))
                .andExpect(status().isCreated())
                .andReturn(), "id");

        // 1. Create memory with message provenance and confidence
        MvcResult mem1Res = mockMvc.perform(post("/api/v1/memories")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope":"PROJECT",
                                  "projectId":"%s",
                                  "sourceMessageId":"%s",
                                  "category":"DECISION",
                                  "title":"Primary Database",
                                  "content":"Use SQLite for MVP",
                                  "importance":5,
                                  "confidence":0.95
                                }
                                """.formatted(projectId, msgId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceMessageId").value(msgId))
                .andExpect(jsonPath("$.sourceConversationId").value(convId))
                .andExpect(jsonPath("$.deduplicated").value(false))
                .andReturn();
        String mem1Id = readField(mem1Res, "id");

        // 2. Deduplication: identical memory returns existing ID
        mockMvc.perform(post("/api/v1/memories")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope":"PROJECT",
                                  "projectId":"%s",
                                  "category":"DECISION",
                                  "title":"Primary Database",
                                  "content":"Use SQLite for MVP",
                                  "importance":5
                                }
                                """.formatted(projectId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(mem1Id))
                .andExpect(jsonPath("$.deduplicated").value(true));

        // 3. Conflict detection & versioning: same title with new content supersedes mem1
        MvcResult mem2Res = mockMvc.perform(post("/api/v1/memories")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope":"PROJECT",
                                  "projectId":"%s",
                                  "category":"DECISION",
                                  "title":"Primary Database",
                                  "content":"Use SQLite with WAL mode",
                                  "importance":5
                                }
                                """.formatted(projectId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.conflictDetected").value(true))
                .andExpect(jsonPath("$.previousVersionId").value(mem1Id))
                .andReturn();
        String mem2Id = readField(mem2Res, "id");

        mockMvc.perform(get("/api/v1/memories/{id}", mem1Id).header("X-API-Key", apiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.supersededById").value(mem2Id));

        // 4. PATCH content creates version 3 and preserves mem2
        MvcResult mem3Res = mockMvc.perform(patch("/api/v1/memories/{id}", mem2Id)
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"Use SQLite with WAL mode and busy_timeout"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previousVersionId").value(mem2Id))
                .andReturn();
        String mem3Id = readField(mem3Res, "id");
        assertThat(mem3Id).isNotEqualTo(mem2Id);

        // 5. Past expiresAt is rejected
        mockMvc.perform(post("/api/v1/memories")
                        .header("X-API-Key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "scope":"GLOBAL",
                                  "category":"TASK",
                                  "title":"Expired",
                                  "content":"Old",
                                  "expiresAt":"2020-01-01T00:00:00Z"
                                }
                                """))
                .andExpect(status().isBadRequest());

        // 6. Already-expired memory in DB is excluded from search and context
        User user = userRepository.findById(userId).orElseThrow();
        Memory expired = new Memory(user, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.TASK, "Temp Note", "Should not appear", null, 5);
        expired.setExpiresAt(Instant.now().minusSeconds(60));
        memoryRepository.save(expired);

        mockMvc.perform(get("/api/v1/memories").header("X-API-Key", apiKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(mem3Id));

        // 7. Context retrieval returns enriched metadata, project summary, and respects budget
        mockMvc.perform(get("/api/v1/context")
                        .header("X-API-Key", apiKey)
                        .param("projectId", projectId)
                        .param("maxChars", "500"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.project.name").value("IntelProj"))
                .andExpect(jsonPath("$.memories.length()").value(1))
                .andExpect(jsonPath("$.metadata.budgetChars").value(500))
                .andExpect(jsonPath("$.sourceIds").isArray());
    }

    private String readField(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(field).asText();
    }
}
