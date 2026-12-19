package com.omnimemory.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.omnimemory.user.User;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class HybridMemoryRetrieverTest {

    @Test
    void boostsSemanticallySimilarMemoryWithoutExactKeywordMatch() {
        MemoryRepository repo = mock(MemoryRepository.class);
        KeywordSqlMemoryRetriever keywordRetriever = new KeywordSqlMemoryRetriever(repo);
        User alice = new User("alice", "alice@example.com", "hash");

        Memory dbMemory = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.DECISION, "Storage", "Use SQLite WAL mode.", null, 3);
        ReflectionTestUtils.setField(dbMemory, "id", "m-db");
        dbMemory.setContentHash("h-db");

        Memory uiMemory = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.PREFERENCE, "Theme", "Use dark mode.", null, 3);
        ReflectionTestUtils.setField(uiMemory, "id", "m-ui");
        uiMemory.setContentHash("h-ui");

        when(repo.findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", MemoryScope.GLOBAL))
                .thenReturn(List.of(uiMemory, dbMemory));

        EmbeddingClient client = text -> {
            if (text.contains("database") || text.contains("SQLite")) {
                return new double[] {1.0, 0.0};
            }
            return new double[] {0.0, 1.0};
        };

        HybridMemoryRetriever hybrid = new HybridMemoryRetriever(keywordRetriever, client, 50.0);
        List<Memory> ranked = hybrid.retrieveRelevant("u-1", null, null, "database", 10);

        assertThat(ranked).extracting(Memory::getId).containsExactly("m-db", "m-ui");
    }

    @Test
    void fallsBackToKeywordRetrievalWhenEmbeddingsUnavailable() {
        MemoryRepository repo = mock(MemoryRepository.class);
        KeywordSqlMemoryRetriever keywordRetriever = new KeywordSqlMemoryRetriever(repo);
        User alice = new User("alice", "alice@example.com", "hash");

        Memory javaMemory = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Runtime", "Java 25 LTS", null, 3);
        ReflectionTestUtils.setField(javaMemory, "id", "m-java");

        when(repo.findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", MemoryScope.GLOBAL))
                .thenReturn(List.of(javaMemory));

        EmbeddingClient unavailable = text -> new double[0];
        HybridMemoryRetriever hybrid = new HybridMemoryRetriever(keywordRetriever, unavailable, 25.0);

        List<Memory> ranked = hybrid.retrieveRelevant("u-1", null, null, "Java", 10);
        assertThat(ranked).extracting(Memory::getId).containsExactly("m-java");
        assertThat(HybridMemoryRetriever.cosineSimilarity(new double[0], new double[] {1.0})).isZero();
    }
}
