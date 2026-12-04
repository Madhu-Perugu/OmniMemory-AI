package com.omnimemory.memory;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Explainable MVP {@link MemoryRetriever} backed by SQLite JPA queries.
 * Excludes expired and superseded memories, deduplicates, and ranks by scope,
 * importance, confidence, recency, and keyword match.
 */
@Component
public class KeywordSqlMemoryRetriever implements MemoryRetriever {

    private final MemoryRepository memoryRepository;

    public KeywordSqlMemoryRetriever(MemoryRepository memoryRepository) {
        this.memoryRepository = memoryRepository;
    }

    @Override
    public List<Memory> retrieveRelevant(
            String userId,
            String projectId,
            String sessionId,
            String query,
            int limit) {
        Instant now = Instant.now();
        Map<String, Memory> byId = new LinkedHashMap<>();

        if (hasText(sessionId)) {
            memoryRepository
                    .findAllByUserIdAndSessionIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, sessionId)
                    .forEach(m -> byId.putIfAbsent(m.getId(), m));
        }
        if (hasText(projectId)) {
            memoryRepository
                    .findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, projectId)
                    .stream()
                    .filter(m -> m.getScope() == MemoryScope.PROJECT)
                    .forEach(m -> byId.putIfAbsent(m.getId(), m));
        }
        memoryRepository
                .findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, MemoryScope.GLOBAL)
                .forEach(m -> byId.putIfAbsent(m.getId(), m));

        String normalizedQuery = hasText(query) ? query.trim().toLowerCase(Locale.ROOT) : null;
        int cappedLimit = Math.min(Math.max(limit, 1), 100);

        Set<String> seenHashes = new HashSet<>();
        List<ScoredMemory> scored = new ArrayList<>();
        for (Memory memory : byId.values()) {
            if (!memory.isActive() || memory.isExpired(now) || memory.isSuperseded()) {
                continue;
            }
            if (normalizedQuery != null && !matchesQuery(memory, normalizedQuery)) {
                continue;
            }
            if (memory.getContentHash() != null && !seenHashes.add(memory.getContentHash())) {
                continue;
            }
            scored.add(new ScoredMemory(memory, computeScore(memory, normalizedQuery, now)));
        }

        scored.sort(Comparator.comparingDouble(ScoredMemory::score).reversed());

        List<Memory> result = new ArrayList<>(Math.min(scored.size(), cappedLimit));
        for (int i = 0; i < scored.size() && i < cappedLimit; i++) {
            result.add(scored.get(i).memory());
        }
        return result;
    }

    double computeScore(Memory memory, String normalizedQuery, Instant now) {
        double scopeScore = switch (memory.getScope()) {
            case SESSION -> 30.0;
            case PROJECT -> 20.0;
            case GLOBAL -> 10.0;
        };
        double importanceScore = memory.getImportance() * 5.0;
        double confidenceScore = memory.getConfidence() * 10.0;

        double recencyScore = 0.0;
        if (memory.getUpdatedAt() != null) {
            long daysOld = Math.max(0L, Duration.between(memory.getUpdatedAt(), now).toDays());
            recencyScore = Math.max(0.0, 10.0 - (daysOld / 3.0));
        }

        double keywordScore = 0.0;
        if (normalizedQuery != null) {
            if (containsIgnoreCase(memory.getTitle(), normalizedQuery)) {
                keywordScore += 25.0;
            }
            if (containsIgnoreCase(memory.getTags(), normalizedQuery)) {
                keywordScore += 15.0;
            }
            if (containsIgnoreCase(memory.getContent(), normalizedQuery)) {
                keywordScore += 10.0;
            }
        }

        return scopeScore + importanceScore + confidenceScore + recencyScore + keywordScore;
    }

    private boolean matchesQuery(Memory memory, String normalizedQuery) {
        return containsIgnoreCase(memory.getTitle(), normalizedQuery)
                || containsIgnoreCase(memory.getContent(), normalizedQuery)
                || containsIgnoreCase(memory.getTags(), normalizedQuery);
    }

    private boolean containsIgnoreCase(String field, String normalizedQuery) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(normalizedQuery);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private record ScoredMemory(Memory memory, double score) {
    }
}
