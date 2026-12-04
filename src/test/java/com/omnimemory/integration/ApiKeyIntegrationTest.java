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
class ApiKeyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void supportsMultipleKeysRotationRevocationLastUsedAndIsolation() throws Exception {
        String defaultKey = registerUser("key_alice", "key_alice@example.com");
        String bobKey = registerUser("key_bob", "key_bob@example.com");

        // Issue a second key for Alice
        MvcResult createRes = mockMvc.perform(post("/api/v1/auth/keys")
                        .header("X-API-Key", defaultKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"label":"claude-agent"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").value("claude-agent"))
                .andReturn();
        String secondKeyId = readField(createRes, "id");
        String secondRawKey = readField(createRes, "apiKey");

        // Authenticate with the second key
        mockMvc.perform(get("/api/v1/users/me").header("X-API-Key", secondRawKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("key_alice"));

        // Verify list shows both keys and lastUsedAt is populated
        MvcResult listRes = mockMvc.perform(get("/api/v1/auth/keys").header("X-API-Key", defaultKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();
        JsonNode keys = objectMapper.readTree(listRes.getResponse().getContentAsString());
        assertThat(keys.get(0).get("lastUsedAt").isNull()).isFalse();

        // Bob cannot rotate or revoke Alice's key
        mockMvc.perform(post("/api/v1/auth/keys/{id}/rotate", secondKeyId).header("X-API-Key", bobKey))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/auth/keys/{id}", secondKeyId).header("X-API-Key", bobKey))
                .andExpect(status().isNotFound());

        // Rotate the second key: old raw key stops working, new raw key works
        MvcResult rotateRes = mockMvc.perform(post("/api/v1/auth/keys/{id}/rotate", secondKeyId)
                        .header("X-API-Key", defaultKey))
                .andExpect(status().isOk())
                .andReturn();
        String rotatedKeyId = readField(rotateRes, "id");
        String rotatedRawKey = readField(rotateRes, "apiKey");

        mockMvc.perform(get("/api/v1/users/me").header("X-API-Key", secondRawKey))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/me").header("X-API-Key", rotatedRawKey))
                .andExpect(status().isOk());

        // Revoke rotated key and verify it returns 401
        mockMvc.perform(delete("/api/v1/auth/keys/{id}", rotatedKeyId).header("X-API-Key", defaultKey))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/users/me").header("X-API-Key", rotatedRawKey))
                .andExpect(status().isUnauthorized());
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

    private String readField(MvcResult result, String field) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        return node.get(field).asText();
    }
}
