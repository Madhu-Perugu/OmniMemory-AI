package com.omnimemory.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.ConversationRepository;
import com.omnimemory.conversation.Message;
import com.omnimemory.conversation.MessageRepository;
import com.omnimemory.conversation.MessageRole;
import com.omnimemory.memory.dto.ContextResponse;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import com.omnimemory.user.User;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ContextServiceTest {

    @Mock
    private MemoryRetriever memoryRetriever;
    @Mock
    private ProjectService projectService;
    @Mock
    private SessionService sessionService;
    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private MessageRepository messageRepository;

    @InjectMocks
    private ContextService contextService;

    @Test
    void assemblesMemoriesAndRecentMessagesIntoFormattedContext() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project project = new Project(alice, "OmniMemory", null);
        ReflectionTestUtils.setField(project, "id", "p-1");
        Session session = new Session(alice, project, "GEMINI");
        ReflectionTestUtils.setField(session, "id", "s-1");
        Conversation conv = new Conversation(alice, project, session, "Planning", null);
        ReflectionTestUtils.setField(conv, "id", "c-1");

        Memory m1 = new Memory(alice, project, null, null, MemoryScope.PROJECT,
                MemoryCategory.DECISION, "Database", "Use SQLite", "db", 5);
        Message msg1 = new Message(conv, MessageRole.USER, "Hello", 1);
        Message msg2 = new Message(conv, MessageRole.ASSISTANT, "Hi!", 2);

        when(sessionService.findOwnedSession("u-1", "s-1")).thenReturn(session);
        when(memoryRetriever.retrieveRelevant("u-1", "p-1", "s-1", null, 20)).thenReturn(List.of(m1));
        when(conversationRepository.findAllByUserIdAndSessionIdOrderByCreatedAtDesc("u-1", "s-1"))
                .thenReturn(List.of(conv));
        when(messageRepository.findAllByConversationIdOrderBySequenceNumberAsc("c-1"))
                .thenReturn(List.of(msg1, msg2));

        ContextResponse response = contextService.assembleContext("u-1", null, "s-1", null, 20, 1);

        assertThat(response.projectId()).isEqualTo("p-1");
        assertThat(response.sessionId()).isEqualTo("s-1");
        assertThat(response.memories()).hasSize(1);
        assertThat(response.recentMessages()).hasSize(1);
        assertThat(response.recentMessages().getFirst().content()).isEqualTo("Hi!");
        assertThat(response.formattedContext())
                .contains("## Relevant Memories")
                .contains("**Database**: Use SQLite")
                .contains("## Recent Conversation")
                .contains("ASSISTANT: Hi!");
    }

    @Test
    void rejectsMismatchedProjectAndSession() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project p1 = new Project(alice, "P1", null);
        ReflectionTestUtils.setField(p1, "id", "p-1");
        Project p2 = new Project(alice, "P2", null);
        ReflectionTestUtils.setField(p2, "id", "p-2");
        Session session = new Session(alice, p2, "CLAUDE");
        ReflectionTestUtils.setField(session, "id", "s-1");

        when(projectService.findOwnedProject("u-1", "p-1")).thenReturn(p1);
        when(sessionService.findOwnedSession("u-1", "s-1")).thenReturn(session);

        assertThatThrownBy(() -> contextService.assembleContext("u-1", "p-1", "s-1", null, 20, 10))
                .isInstanceOf(BadRequestException.class);
    }
}
