package com.omnimemory.session;

import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.dto.CreateSessionRequest;
import com.omnimemory.session.dto.SessionResponse;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages AI working sessions and enforces user and project ownership.
 */
@Service
public class SessionService {

    private final SessionRepository sessionRepository;
    private final UserService userService;
    private final ProjectService projectService;

    public SessionService(
            SessionRepository sessionRepository,
            UserService userService,
            ProjectService projectService) {
        this.sessionRepository = sessionRepository;
        this.userService = userService;
        this.projectService = projectService;
    }

    @Transactional
    public SessionResponse create(String userId, CreateSessionRequest request) {
        User user = userService.findActiveUser(userId);
        Project project = request.projectId() != null && !request.projectId().isBlank()
                ? projectService.findOwnedProject(userId, request.projectId())
                : null;
        Session session = new Session(user, project, request.clientPlatform().trim());
        return SessionResponse.from(sessionRepository.save(session));
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> list(String userId, String projectId, SessionStatus status) {
        List<Session> sessions;
        if (projectId != null && !projectId.isBlank()) {
            sessions = sessionRepository.findAllByUserIdAndProjectIdOrderByStartedAtDesc(userId, projectId);
            if (status != null) {
                sessions = sessions.stream().filter(s -> s.getStatus() == status).toList();
            }
        } else if (status != null) {
            sessions = sessionRepository.findAllByUserIdAndStatusOrderByStartedAtDesc(userId, status);
        } else {
            sessions = sessionRepository.findAllByUserIdOrderByStartedAtDesc(userId);
        }
        return sessions.stream().map(SessionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public SessionResponse get(String userId, String sessionId) {
        return SessionResponse.from(findOwnedSession(userId, sessionId));
    }

    @Transactional
    public SessionResponse close(String userId, String sessionId) {
        Session session = findOwnedSession(userId, sessionId);
        if (session.getStatus() == SessionStatus.ACTIVE) {
            session.close();
            session = sessionRepository.save(session);
        }
        return SessionResponse.from(session);
    }

    @Transactional(readOnly = true)
    public Session findOwnedSession(String userId, String sessionId) {
        return sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
    }
}
