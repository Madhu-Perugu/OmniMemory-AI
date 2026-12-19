package com.omnimemory.memory;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Hybrid {@link MemoryRetriever} combining {@link KeywordSqlMemoryRetriever} scoring
 * with cosine similarity from {@link EmbeddingClient} when {@code omnimemory.semantic.enabled=true}.
 */
@Component
@Primary
@ConditionalOnProperty(name = "omnimemory.semantic.enabled", havingValue = "true")
public class HybridMemoryRetriever implements MemoryRetriever {

    private static final int MAX_CACHED_EMBEDDINGS = 2_000;

    private final KeywordSqlMemoryRetriever keywordRetriever;
    private final EmbeddingClient embeddingClient;
    private final double semanticWeight;
    private final Map<String, double[]> embeddingCache = Collections.synchronizedMap(
            new LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, double[]> eldest) {
                    return size() > MAX_CACHED_EMBEDDINGS;
                }
            });

    public HybridMemoryRetriever(
            KeywordSqlMemoryRetriever keywordRetriever,
            EmbeddingClient embeddingClient,
            @Value("${omnimemory.semantic.weight:25.0}") double semanticWeight) {
        this.keywordRetriever = keywordRetriever;
        this.embeddingClient = embeddingClient;
        this.semanticWeight = semanticWeight;
    }

    @Override
    public List<Memory> retrieveRelevant(
            String userId,
            String projectId,
            String sessionId,
            String query,
            int limit) {
        int cappedLimit = Math.min(Math.max(limit, 1), 100);
        if (query == null || query.isBlank()) {
            return keywordRetriever.retrieveRelevant(userId, projectId, sessionId, query, cappedLimit);
        }

        double[] queryVec = embeddingClient.embed(query.trim());
        if (queryVec.length == 0) {
            return keywordRetriever.retrieveRelevant(userId, projectId, sessionId, query, cappedLimit);
        }

        int candidateLimit = Math.min(Math.max(cappedLimit * 3, 50), 100);
        List<Memory> candidates = keywordRetriever.retrieveRelevant(userId, projectId, sessionId, null, candidateLimit);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Instant now = Instant.now();
        String normalizedQuery = query.trim().toLowerCase(Locale.ROOT);
        List<Scored> scored = new ArrayList<>(candidates.size());
        for (Memory memory : candidates) {
            double baseScore = keywordRetriever.computeScore(memory, normalizedQuery, now);
            double[] memVec = embedMemory(memory);
            double similarity = cosineSimilarity(queryVec, memVec);
            scored.add(new Scored(memory, baseScore + (similarity * semanticWeight)));
        }

        scored.sort(Comparator.comparingDouble(Scored::score).reversed());
        List<Memory> result = new ArrayList<>(Math.min(scored.size(), cappedLimit));
        for (int i = 0; i < scored.size() && i < cappedLimit; i++) {
            result.add(scored.get(i).memory());
        }
        return result;
    }

    private double[] embedMemory(Memory memory) {
        String cacheKey = memory.getId() + ":" + (memory.getContentHash() != null ? memory.getContentHash() : "");
        double[] cached = embeddingCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        String text = memory.getTitle() + "\n" + memory.getContent();
        double[] computed = embeddingClient.embed(text);
        if (computed.length > 0) {
            embeddingCache.put(cacheKey, computed);
        }
        return computed;
    }

    static double cosineSimilarity(double[] a, double[] b) {
        if (a == null || b == null || a.length == 0 || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denom = Math.sqrt(normA) * Math.sqrt(normB);
        return denom == 0.0 ? 0.0 : Math.max(0.0, dot / denom);
    }

    private record Scored(Memory memory, double score) {
    }
}
