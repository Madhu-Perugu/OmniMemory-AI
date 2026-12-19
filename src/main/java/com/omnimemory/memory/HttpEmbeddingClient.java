package com.omnimemory.memory;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * HTTP {@link EmbeddingClient} supporting Ollama ({@code /api/embeddings}) and
 * OpenAI-compatible ({@code /v1/embeddings}) endpoints via Spring {@link RestClient}.
 */
@Component
@ConditionalOnProperty(name = "omnimemory.semantic.enabled", havingValue = "true")
public class HttpEmbeddingClient implements EmbeddingClient {

    private static final Logger log = LoggerFactory.getLogger(HttpEmbeddingClient.class);

    private final RestClient restClient;
    private final String endpoint;
    private final String model;
    private final String apiKey;

    public HttpEmbeddingClient(
            @Value("${omnimemory.semantic.endpoint:http://localhost:11434/api/embeddings}") String endpoint,
            @Value("${omnimemory.semantic.model:nomic-embed-text}") String model,
            @Value("${omnimemory.semantic.api-key:}") String apiKey) {
        this.restClient = RestClient.create();
        this.endpoint = endpoint;
        this.model = model;
        this.apiKey = apiKey != null ? apiKey.trim() : "";
    }

    @Override
    public double[] embed(String text) {
        if (text == null || text.isBlank()) {
            return new double[0];
        }
        try {
            boolean openAiStyle = endpoint.contains("/v1/embeddings");
            Map<String, Object> payload = openAiStyle
                    ? Map.of("model", model, "input", text)
                    : Map.of("model", model, "prompt", text);

            RestClient.RequestBodySpec req = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON);
            if (!apiKey.isEmpty()) {
                req = req.header("Authorization", "Bearer " + apiKey);
            }
            JsonNode root = req.body(payload).retrieve().body(JsonNode.class);
            if (root == null) {
                return new double[0];
            }
            JsonNode vectorNode = root.has("embedding")
                    ? root.get("embedding")
                    : root.path("data").path(0).path("embedding");
            if (!vectorNode.isArray() || vectorNode.isEmpty()) {
                return new double[0];
            }
            double[] vec = new double[vectorNode.size()];
            for (int i = 0; i < vectorNode.size(); i++) {
                vec[i] = vectorNode.get(i).asDouble();
            }
            return vec;
        } catch (Exception ex) {
            log.warn("Embedding request failed; falling back to keyword ranking: {}", ex.getMessage());
            return new double[0];
        }
    }
}
