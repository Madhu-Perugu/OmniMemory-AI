package com.omnimemory.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.omnimemory.project.Project;
import com.omnimemory.session.Session;
import com.omnimemory.user.User;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class KeywordSqlMemoryRetrieverTest {

    @Mock
    private MemoryRepository memoryRepository;

    @InjectMocks
    private KeywordSqlMemoryRetriever retriever;

    @Test
    void ranksSessionOverProjectOverGlobalAndExcludesExpiredSupersededDuplicates() {
        User alice = new User("alice", "alice@example.com", "h");
        Project p1 = new Project(alice, "P1", null);
        ReflectionTestUtils.setField(p1, "id", "p-1");
        Session s1 = new Session(alice, p1, "CLAUDE");
        ReflectionTestUtils.setField(s1, "id", "s-1");

        Instant now = Instant.now();

        Memory sessionMem = memory("m-s", alice, p1, s1, MemoryScope.SESSION, "S", "Session task", "hash-s", 3, now);
        Memory projectMem = memory("m-p", alice, p1, null, MemoryScope.PROJECT, "P", "Project rule", "hash-p", 5, now);
        Memory globalMem = memory("m-g", alice, null, null, MemoryScope.GLOBAL, "G", "Global pref", "hash-g", 4, now);
        Memory dupGlobal = memory("m-gd", alice, null, null, MemoryScope.GLOBAL, "G-dup", "Global pref dup", "hash-g", 4, now);

        Memory expired = memory("m-exp", alice, p1, null, MemoryScope.PROJECT, "Exp", "Old", "hash-exp", 5, now);
        expired.setExpiresAt(now.minusSeconds(60));

        Memory superseded = memory("m-sup", alice, p1, null, MemoryScope.PROJECT, "Sup", "Old ver", "hash-sup", 5, now);
        superseded.setSupersededById("newer-id");

        when(memoryRepository.findAllByUserIdAndSessionIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", "s-1"))
                .thenReturn(List.of(sessionMem));
        when(memoryRepository.findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", "p-1"))
                .thenReturn(List.of(projectMem, expired, superseded));
        when(memoryRepository.findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", MemoryScope.GLOBAL))
                .thenReturn(List.of(globalMem, dupGlobal));

        List<Memory> ranked = retriever.retrieveRelevant("u-1", "p-1", "s-1", null, 20);

        assertThat(ranked).extracting(Memory::getTitle).containsExactly("S", "P", "G");
    }

    @Test
    void returnsEmptyListWhenNoMemoriesMatch() {
        when(memoryRepository.findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", MemoryScope.GLOBAL))
                .thenReturn(List.of());

        List<Memory> ranked = retriever.retrieveRelevant("u-1", null, null, "nonexistent", 10);
        assertThat(ranked).isEmpty();
    }

    @Test
    void isolatesProjectMemoriesAcrossProjects() {
        User alice = new User("alice", "alice@example.com", "h");
        Project p2 = new Project(alice, "P2", null);
        ReflectionTestUtils.setField(p2, "id", "p-2");
        Memory p2Mem = memory("m-p2", alice, p2, null, MemoryScope.PROJECT, "P2-Only", "Secret P2", "hash-p2", 5, Instant.now());

        when(memoryRepository.findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", "p-1"))
                .thenReturn(List.of());
        when(memoryRepository.findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", MemoryScope.GLOBAL))
                .thenReturn(List.of());

        List<Memory> p1Results = retriever.retrieveRelevant("u-1", "p-1", null, null, 20);
        assertThat(p1Results).doesNotContain(p2Mem).isEmpty();
    }

    private Memory memory(
            String id, User user, Project project, Session session, MemoryScope scope,
            String title, String content, String hash, int importance, Instant updatedAt) {
        Memory m = new Memory(user, project, session, null, scope, MemoryCategory.FACT, title, content, null, importance);
        ReflectionTestUtils.setField(m, "id", id);
        m.setContentHash(hash);
        ReflectionTestUtils.setField(m, "updatedAt", updatedAt);
        return m;
    }
}
