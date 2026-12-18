package com.omnimemory.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.conversation.ConversationService;
import com.omnimemory.conversation.MessageRepository;
import com.omnimemory.memory.dto.CreateMemoryRequest;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MemoryServiceTest {

    @Mock
    private MemoryRepository memoryRepository;
    @Mock
    private UserService userService;
    @Mock
    private ProjectService projectService;
    @Mock
    private SessionService sessionService;
    @Mock
    private ConversationService conversationService;
    @Mock
    private MessageRepository messageRepository;

    @InjectMocks
    private MemoryService memoryService;

    @Test
    void rejectsGlobalMemoryWithProjectId() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project project = new Project(alice, "Omni", null);
        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(projectService.findOwnedProject("u-1", "p-1")).thenReturn(project);

        CreateMemoryRequest request = new CreateMemoryRequest(
                MemoryScope.GLOBAL, "p-1", null, null,
                MemoryCategory.PREFERENCE, "Style", "Keep it brief", null, 3);

        assertThatThrownBy(() -> memoryService.create("u-1", request))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void inheritsProjectFromSessionForSessionScopedMemory() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project project = new Project(alice, "Omni", null);
        ReflectionTestUtils.setField(project, "id", "p-1");
        Session session = new Session(alice, project, "CLAUDE");
        ReflectionTestUtils.setField(session, "id", "s-1");

        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(sessionService.findOwnedSession("u-1", "s-1")).thenReturn(session);
        when(memoryRepository.save(any(Memory.class))).thenAnswer(inv -> inv.getArgument(0));

        MemoryResponse response = memoryService.create("u-1", new CreateMemoryRequest(
                MemoryScope.SESSION, null, "s-1", null,
                MemoryCategory.TASK, "Current task", "Build REST APIs", "rest", 4));

        assertThat(response.scope()).isEqualTo(MemoryScope.SESSION);
        assertThat(response.projectId()).isEqualTo("p-1");
        assertThat(response.sessionId()).isEqualTo("s-1");
    }

    @Test
    void filtersMemoriesByQueryAcrossTitleContentAndTags() {
        User alice = new User("alice", "alice@example.com", "hash");
        Memory m1 = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.DECISION, "Database", "Use SQLite for MVP", "db,sqlite", 5);
        Memory m2 = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.PREFERENCE, "Formatting", "Prefer spaces", "style", 2);

        when(memoryRepository.findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1"))
                .thenReturn(List.of(m1, m2));

        List<MemoryResponse> results = memoryService.search("u-1", null, null, null, null, "sqlite", null);
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().title()).isEqualTo("Database");
    }

    @Test
    void filtersInactiveMemoriesWhenActiveIsFalse() {
        User alice = new User("alice", "alice@example.com", "hash");
        Memory activeMem = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Active", "Still active", null, 3);
        Memory inactiveMem = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Archived", "Old fact", null, 2);
        inactiveMem.setActive(false);

        when(memoryRepository.findAllByUserIdOrderByImportanceDescUpdatedAtDesc("u-1"))
                .thenReturn(List.of(activeMem, inactiveMem));

        List<MemoryResponse> results = memoryService.search("u-1", null, null, null, null, null, false);
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().title()).isEqualTo("Archived");
    }

    @Test
    void filtersByBothProjectIdAndSessionIdWhenBothProvided() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project p1 = new Project(alice, "P1", null);
        ReflectionTestUtils.setField(p1, "id", "p-1");
        Project p2 = new Project(alice, "P2", null);
        ReflectionTestUtils.setField(p2, "id", "p-2");
        Session s1 = new Session(alice, p1, "CLAUDE");
        ReflectionTestUtils.setField(s1, "id", "s-1");

        Memory match = new Memory(alice, p1, s1, null, MemoryScope.SESSION,
                MemoryCategory.TASK, "Match", "Matches p-1 and s-1", null, 3);
        Memory wrongProject = new Memory(alice, p2, s1, null, MemoryScope.SESSION,
                MemoryCategory.TASK, "Other", "Different project", null, 3);

        when(memoryRepository.findAllByUserIdAndSessionIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1", "s-1"))
                .thenReturn(List.of(match, wrongProject));

        List<MemoryResponse> results = memoryService.search("u-1", null, "p-1", "s-1", null, null, true);
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().title()).isEqualTo("Match");
    }

    @Test
    void deactivatesOwnedMemory() {
        User alice = new User("alice", "alice@example.com", "hash");
        Memory memory = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Title", "Content", null, 3);
        when(memoryRepository.findByIdAndUserId("m-1", "u-1")).thenReturn(Optional.of(memory));

        memoryService.deactivate("u-1", "m-1");
        assertThat(memory.isActive()).isFalse();
    }

    @Test
    void exportsAndImportsMemoriesWithDeduplicationCount() {
        User alice = new User("alice", "alice@example.com", "hash");
        Memory existing = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.PREFERENCE, "Style", "Keep it brief", null, 3);
        ReflectionTestUtils.setField(existing, "id", "m-1");
        when(memoryRepository.findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1"))
                .thenReturn(List.of(existing));

        var exported = memoryService.exportMemories("u-1", false);
        assertThat(exported.count()).isEqualTo(1);
        assertThat(exported.memories().getFirst().id()).isEqualTo("m-1");

        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(memoryRepository.findAllByUserIdAndContentHashAndActiveTrue(org.mockito.ArgumentMatchers.eq("u-1"), any()))
                .thenReturn(List.of(existing));

        CreateMemoryRequest dupReq = new CreateMemoryRequest(
                MemoryScope.GLOBAL, null, null, null,
                MemoryCategory.PREFERENCE, "Style", "Keep it brief", null, 3);
        var imported = memoryService.importMemories("u-1",
                new com.omnimemory.memory.dto.MemoryImportRequest(List.of(dupReq)));
        assertThat(imported.totalSubmitted()).isEqualTo(1);
        assertThat(imported.imported()).isZero();
        assertThat(imported.deduplicated()).isEqualTo(1);
    }

    @Test
    void returnsChronologicalVersionHistory() {
        User alice = new User("alice", "alice@example.com", "hash");
        ReflectionTestUtils.setField(alice, "id", "u-1");
        Memory v1 = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Stack", "Java 21", null, 3);
        ReflectionTestUtils.setField(v1, "id", "m-1");
        v1.setSupersededById("m-2");
        Memory v2 = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Stack", "Java 25", null, 3);
        ReflectionTestUtils.setField(v2, "id", "m-2");
        v2.setPreviousVersion(v1);

        when(memoryRepository.findByIdAndUserId("m-1", "u-1")).thenReturn(Optional.of(v1));
        when(memoryRepository.findByIdAndUserId("m-2", "u-1")).thenReturn(Optional.of(v2));

        List<MemoryResponse> history = memoryService.getHistory("u-1", "m-1");
        assertThat(history).extracting(MemoryResponse::id).containsExactly("m-1", "m-2");
    }

    @Test
    void deactivatesOnlyExpiredMemories() {
        User alice = new User("alice", "alice@example.com", "hash");
        Memory expired = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.TASK, "Old", "Expired", null, 3);
        expired.setExpiresAt(java.time.Instant.now().minusSeconds(60));
        Memory active = new Memory(alice, null, null, null, MemoryScope.GLOBAL,
                MemoryCategory.FACT, "Keep", "Still valid", null, 3);
        when(memoryRepository.findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc("u-1"))
                .thenReturn(List.of(expired, active));

        var result = memoryService.deactivateExpired("u-1");
        assertThat(result.deactivatedCount()).isEqualTo(1);
        assertThat(expired.isActive()).isFalse();
        assertThat(active.isActive()).isTrue();
    }
}
