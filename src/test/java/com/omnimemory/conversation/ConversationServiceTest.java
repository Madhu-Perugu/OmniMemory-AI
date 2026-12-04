package com.omnimemory.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.conversation.dto.AppendMessageRequest;
import com.omnimemory.conversation.dto.ConversationResponse;
import com.omnimemory.conversation.dto.CreateConversationRequest;
import com.omnimemory.conversation.dto.MessageResponse;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {

    @Mock
    private ConversationRepository conversationRepository;
    @Mock
    private MessageRepository messageRepository;
    @Mock
    private UserService userService;
    @Mock
    private ProjectService projectService;
    @Mock
    private SessionService sessionService;

    @InjectMocks
    private ConversationService conversationService;

    @Test
    void inheritsProjectFromSessionWhenProjectIdOmitted() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project project = new Project(alice, "OmniMemory", null);
        ReflectionTestUtils.setField(project, "id", "p-1");
        Session session = new Session(alice, project, "CLAUDE");
        ReflectionTestUtils.setField(session, "id", "s-1");

        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(sessionService.findOwnedSession("u-1", "s-1")).thenReturn(session);
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> inv.getArgument(0));

        ConversationResponse response = conversationService.create(
                "u-1", new CreateConversationRequest(null, "s-1", " Thread ", null));

        assertThat(response.projectId()).isEqualTo("p-1");
        assertThat(response.sessionId()).isEqualTo("s-1");
        assertThat(response.title()).isEqualTo("Thread");
    }

    @Test
    void rejectsMismatchedProjectAndSession() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project p1 = new Project(alice, "P1", null);
        ReflectionTestUtils.setField(p1, "id", "p-1");
        Project p2 = new Project(alice, "P2", null);
        ReflectionTestUtils.setField(p2, "id", "p-2");
        Session session = new Session(alice, p2, "GEMINI");
        ReflectionTestUtils.setField(session, "id", "s-1");

        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(projectService.findOwnedProject("u-1", "p-1")).thenReturn(p1);
        when(sessionService.findOwnedSession("u-1", "s-1")).thenReturn(session);

        assertThatThrownBy(() -> conversationService.create(
                "u-1", new CreateConversationRequest("p-1", "s-1", "Title", null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void incrementsSequenceNumberWhenAppendingMessages() {
        User alice = new User("alice", "alice@example.com", "hash");
        Conversation conv = new Conversation(alice, null, null, "Chat", null);
        ReflectionTestUtils.setField(conv, "id", "c-1");
        Message previous = new Message(conv, MessageRole.USER, "Hi", 2);

        when(conversationRepository.findByIdAndUserId("c-1", "u-1")).thenReturn(Optional.of(conv));
        when(messageRepository.findTopByConversationIdOrderBySequenceNumberDesc("c-1"))
                .thenReturn(Optional.of(previous));
        when(messageRepository.save(any(Message.class))).thenAnswer(inv -> inv.getArgument(0));

        MessageResponse appended = conversationService.appendMessage(
                "u-1", "c-1", new AppendMessageRequest(MessageRole.ASSISTANT, "Hello!"));

        assertThat(appended.sequenceNumber()).isEqualTo(3);
        assertThat(appended.role()).isEqualTo(MessageRole.ASSISTANT);
    }

    @Test
    void throwsNotFoundWhenConversationNotOwnedByUser() {
        when(conversationRepository.findByIdAndUserId("c-1", "u-2")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> conversationService.get("u-2", "c-1"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
