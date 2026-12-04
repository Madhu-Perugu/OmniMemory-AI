package com.omnimemory.memory;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.ConversationService;
import com.omnimemory.memory.dto.CreateMemoryRequest;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.memory.dto.UpdateMemoryRequest;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages scoped memories (GLOBAL, PROJECT, SESSION) with strict user ownership and validation.
 */
@Service
public class MemoryService {

    private final MemoryRepository memoryRepository;
    private final UserService userService;
    private final ProjectService projectService;
    private final SessionService sessionService;
    private final ConversationService conversationService;

    public MemoryService(
            MemoryRepository memoryRepository,
            UserService userService,
            ProjectService projectService,
            SessionService sessionService,
            ConversationService conversationService) {
        this.memoryRepository = memoryRepository;
        this.userService = userService;
        this.projectService = projectService;
        this.sessionService = sessionService;
        this.conversationService = conversationService;
    }

    @Transactional
    public MemoryResponse create(String userId, CreateMemoryRequest request) {
        User user = userService.findActiveUser(userId);
        Project project = hasText(request.projectId())
                ? projectService.findOwnedProject(userId, request.projectId())
                : null;
        Session session = hasText(request.sessionId())
                ? sessionService.findOwnedSession(userId, request.sessionId())
                : null;
        Conversation sourceConversation = hasText(request.sourceConversationId())
                ? conversationService.findOwnedConversation(userId, request.sourceConversationId())
                : null;

        project = validateScopeAndResolveProject(request.scope(), project, session);

        int importance = request.importance() != null ? request.importance() : 3;
        Memory memory = new Memory(
                user,
                project,
                session,
                sourceConversation,
                request.scope(),
                request.category(),
                request.title().trim(),
                request.content().trim(),
                trimToNull(request.tags()),
                importance);
        return MemoryResponse.from(memoryRepository.save(memory));
    }

    @Transactional(readOnly = true)
    public List<MemoryResponse> search(
            String userId,
            MemoryScope scope,
            String projectId,
            String sessionId,
            MemoryCategory category,
            String query,
            Boolean active) {
        boolean targetActive = active == null || active;
        List<Memory> candidates;
        if (!targetActive) {
            candidates = memoryRepository.findAllByUserIdOrderByImportanceDescUpdatedAtDesc(userId);
        } else if (hasText(sessionId)) {
            candidates = memoryRepository
                    .findAllByUserIdAndSessionIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, sessionId);
        } else if (hasText(projectId)) {
            candidates = memoryRepository
                    .findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, projectId);
        } else if (scope != null) {
            candidates = memoryRepository
                    .findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId, scope);
        } else {
            candidates = memoryRepository
                    .findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId);
        }

        String normalizedQuery = hasText(query) ? query.trim().toLowerCase(Locale.ROOT) : null;
        return candidates.stream()
                .filter(m -> m.isActive() == targetActive)
                .filter(m -> scope == null || m.getScope() == scope)
                .filter(m -> !hasText(projectId) || (m.getProject() != null && projectId.equals(m.getProject().getId())))
                .filter(m -> !hasText(sessionId) || (m.getSession() != null && sessionId.equals(m.getSession().getId())))
                .filter(m -> category == null || m.getCategory() == category)
                .filter(m -> normalizedQuery == null || matchesQuery(m, normalizedQuery))
                .map(MemoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public MemoryResponse get(String userId, String memoryId) {
        return MemoryResponse.from(findOwnedMemory(userId, memoryId));
    }

    @Transactional
    public MemoryResponse update(String userId, String memoryId, UpdateMemoryRequest request) {
        Memory memory = findOwnedMemory(userId, memoryId);
        if (request.category() != null) {
            memory.setCategory(request.category());
        }
        if (request.title() != null) {
            String trimmed = request.title().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("title must not be blank");
            }
            memory.setTitle(trimmed);
        }
        if (request.content() != null) {
            String trimmed = request.content().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("content must not be blank");
            }
            memory.setContent(trimmed);
        }
        if (request.tags() != null) {
            memory.setTags(trimToNull(request.tags()));
        }
        if (request.importance() != null) {
            memory.setImportance(request.importance());
        }
        if (request.active() != null) {
            memory.setActive(request.active());
        }
        return MemoryResponse.from(memoryRepository.save(memory));
    }

    @Transactional
    public void deactivate(String userId, String memoryId) {
        Memory memory = findOwnedMemory(userId, memoryId);
        memory.setActive(false);
        memoryRepository.save(memory);
    }

    @Transactional(readOnly = true)
    public Memory findOwnedMemory(String userId, String memoryId) {
        return memoryRepository.findByIdAndUserId(memoryId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Memory not found"));
    }

    private Project validateScopeAndResolveProject(MemoryScope scope, Project project, Session session) {
        return switch (scope) {
            case GLOBAL -> {
                if (project != null || session != null) {
                    throw new BadRequestException("GLOBAL memory must not specify projectId or sessionId");
                }
                yield null;
            }
            case PROJECT -> {
                if (project == null) {
                    throw new BadRequestException("PROJECT memory requires projectId");
                }
                if (session != null) {
                    throw new BadRequestException("PROJECT memory must not specify sessionId");
                }
                yield project;
            }
            case SESSION -> {
                if (session == null) {
                    throw new BadRequestException("SESSION memory requires sessionId");
                }
                if (session.getProject() != null) {
                    if (project != null && !project.getId().equals(session.getProject().getId())) {
                        throw new BadRequestException("Session does not belong to the specified project");
                    }
                    yield session.getProject();
                }
                yield project;
            }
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

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
