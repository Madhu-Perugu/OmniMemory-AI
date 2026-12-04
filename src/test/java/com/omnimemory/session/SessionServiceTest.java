package com.omnimemory.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.dto.CreateSessionRequest;
import com.omnimemory.session.dto.SessionResponse;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    private SessionRepository sessionRepository;
    @Mock
    private UserService userService;
    @Mock
    private ProjectService projectService;

    @InjectMocks
    private SessionService sessionService;

    @Test
    void createsActiveSessionScopedToProject() {
        User alice = new User("alice", "alice@example.com", "hash");
        Project project = new Project(alice, "OmniMemory", null);
        ReflectionTestUtils.setField(project, "id", "p-1");

        when(userService.findActiveUser("u-1")).thenReturn(alice);
        when(projectService.findOwnedProject("u-1", "p-1")).thenReturn(project);
        when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionResponse response = sessionService.create(
                "u-1", new CreateSessionRequest("p-1", " CLAUDE "));

        assertThat(response.projectId()).isEqualTo("p-1");
        assertThat(response.clientPlatform()).isEqualTo("CLAUDE");
        assertThat(response.status()).isEqualTo(SessionStatus.ACTIVE);
        assertThat(response.endedAt()).isNull();
    }

    @Test
    void closesActiveSessionAndIsIdempotent() {
        User alice = new User("alice", "alice@example.com", "hash");
        Session session = new Session(alice, null, "GEMINI");
        when(sessionRepository.findByIdAndUserId("s-1", "u-1")).thenReturn(Optional.of(session));
        when(sessionRepository.save(any(Session.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionResponse closed = sessionService.close("u-1", "s-1");
        Instant firstEndedAt = closed.endedAt();
        assertThat(closed.status()).isEqualTo(SessionStatus.CLOSED);
        assertThat(firstEndedAt).isNotNull();

        SessionResponse closedAgain = sessionService.close("u-1", "s-1");
        assertThat(closedAgain.endedAt()).isEqualTo(firstEndedAt);
    }

    @Test
    void filtersSessionsByProjectAndStatus() {
        User alice = new User("alice", "alice@example.com", "hash");
        Session active = new Session(alice, null, "CLAUDE");
        Session closed = new Session(alice, null, "CHATGPT");
        closed.close();

        when(sessionRepository.findAllByUserIdAndProjectIdOrderByStartedAtDesc("u-1", "p-1"))
                .thenReturn(List.of(active, closed));

        List<SessionResponse> results = sessionService.list("u-1", "p-1", SessionStatus.ACTIVE);
        assertThat(results).hasSize(1);
        assertThat(results.getFirst().clientPlatform()).isEqualTo("CLAUDE");
    }

    @Test
    void throwsNotFoundWhenSessionNotOwnedByUser() {
        when(sessionRepository.findByIdAndUserId("s-1", "u-2")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sessionService.get("u-2", "s-1"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
