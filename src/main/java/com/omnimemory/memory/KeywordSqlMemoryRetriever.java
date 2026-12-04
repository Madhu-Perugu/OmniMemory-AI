package com.omnimemory.memory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * MVP {@link MemoryRetriever} backed by SQLite JPA queries and keyword/importance filtering.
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
        Map<String, Memory> combined = new LinkedHashMap<>();

        if (hasText(sessionId)) {
            memoryRepository
                    .findAllByUserIdAndSessionIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, sessionId)
                    .forEach(m -> combined.putIfAbsent(m.getId(), m));
        }
        if (hasText(projectId)) {
            memoryRepository
                    .findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, projectId)
                    .stream()
                    .filter(m -> m.getScope() == MemoryScope.PROJECT)
                    .forEach(m -> combined.putIfAbsent(m.getId(), m));
        }
        memoryRepository
                .findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, MemoryScope.GLOBAL)
                .forEach(m -> combined.putIfAbsent(m.getId(), m));

        String normalizedQuery = hasText(query) ? query.trim().toLowerCase(Locale.ROOT) : null;
        int cappedLimit = Math.min(Math.max(limit, 1), 100);

        List<Memory> filtered = new ArrayList<>();
        for (Memory memory : combined.values()) {
            if (normalizedQuery == null || matchesQuery(memory, normalizedQuery)) {
                filtered.add(memory);
            }
        }

        filtered.sort(Comparator
                .comparingInt((Memory m) -> scopePriority(m.getScope())).reversed()
                .thenComparing(Comparator.comparingInt(Memory::getImportance).reversed())
                .thenComparing(Memory::getUpdatedAt, Comparator.nullsLast(Comparator.reverseOrder())));

        return filtered.size() > cappedLimit ? filtered.subList(0, cappedLimit) : filtered;
    }

    private int scopePriority(MemoryScope scope) {
        return switch (scope) {
            case SESSION -> 3;
            case PROJECT -> 2;
            case GLOBAL -> 1;
        };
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
}
