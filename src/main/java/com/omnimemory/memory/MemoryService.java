package com.omnimemory.memory;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.ConversationService;
import com.omnimemory.conversation.Message;
import com.omnimemory.conversation.MessageRepository;
import com.omnimemory.memory.dto.CreateMemoryRequest;
import com.omnimemory.memory.dto.ExpiredCleanupResponse;
import com.omnimemory.memory.dto.MemoryExportResponse;
import com.omnimemory.memory.dto.MemoryImportRequest;
import com.omnimemory.memory.dto.MemoryImportResponse;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.memory.dto.UpdateMemoryRequest;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages scoped memories (GLOBAL, PROJECT, SESSION) with deduplication, versioning,
 * expiration, provenance, conflict detection, and strict user ownership.
 */
@Service
public class MemoryService {

    private final MemoryRepository memoryRepository;
    private final UserService userService;
    private final ProjectService projectService;
    private final SessionService sessionService;
    private final ConversationService conversationService;
    private final MessageRepository messageRepository;

    public MemoryService(
            MemoryRepository memoryRepository,
            UserService userService,
            ProjectService projectService,
            SessionService sessionService,
            ConversationService conversationService,
            MessageRepository messageRepository) {
        this.memoryRepository = memoryRepository;
        this.userService = userService;
        this.projectService = projectService;
        this.sessionService = sessionService;
        this.conversationService = conversationService;
        this.messageRepository = messageRepository;
    }

    @Transactional
    public MemoryResponse create(String userId, CreateMemoryRequest request) {
        Instant now = Instant.now();
        if (request.expiresAt() != null && !request.expiresAt().isAfter(now)) {
            throw new BadRequestException("expiresAt must be in the future");
        }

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
        Message sourceMessage = hasText(request.sourceMessageId())
                ? findOwnedMessage(userId, request.sourceMessageId(), sourceConversation)
                : null;

        if (sourceConversation == null && sourceMessage != null) {
            sourceConversation = sourceMessage.getConversation();
        }

        project = validateScopeAndResolveProject(request.scope(), project, session);

        String title = request.title().trim();
        String content = request.content().trim();
        String projectId = project != null ? project.getId() : null;
        String sessionId = session != null ? session.getId() : null;
        String contentHash = computeContentHash(request.scope(), projectId, sessionId, title, content);

        List<Memory> duplicates = memoryRepository.findAllByUserIdAndContentHashAndActiveTrue(userId, contentHash);
        for (Memory dup : duplicates) {
            if (!dup.isExpired(now)) {
                return MemoryResponse.from(dup, true, false);
            }
        }

        Memory toSupersede = resolveSupersededMemory(
                userId, request.supersedesMemoryId(), request.scope(), projectId, sessionId, title, now);

        int importance = request.importance() != null ? request.importance() : 3;
        double confidence = request.confidence() != null ? request.confidence() : 1.0;

        Memory memory = new Memory(
                user,
                project,
                session,
                sourceConversation,
                request.scope(),
                request.category(),
                title,
                content,
                trimToNull(request.tags()),
                importance);
        memory.setSourceMessage(sourceMessage);
        memory.setContentHash(contentHash);
        memory.setConfidence(confidence);
        memory.setExpiresAt(request.expiresAt());
        if (toSupersede != null) {
            memory.setPreviousVersion(toSupersede);
        }

        Memory saved = memoryRepository.save(memory);
        boolean conflictDetected = false;
        if (toSupersede != null) {
            toSupersede.setActive(false);
            toSupersede.setSupersededById(saved.getId());
            memoryRepository.save(toSupersede);
            conflictDetected = true;
        }
        return MemoryResponse.from(saved, false, conflictDetected);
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
        Instant now = Instant.now();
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
                .filter(m -> !targetActive || !m.isExpired(now))
                .filter(m -> scope == null || m.getScope() == scope)
                .filter(m -> !hasText(projectId) || (m.getProject() != null && projectId.equals(m.getProject().getId())))
                .filter(m -> !hasText(sessionId) || (m.getSession() != null && sessionId.equals(m.getSession().getId())))
                .filter(m -> category == null || m.getCategory() == category)
                .filter(m -> normalizedQuery == null || matchesQuery(m, normalizedQuery))
                .map(MemoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<MemoryResponse> listPaged(
            String userId,
            MemoryScope scope,
            String projectId,
            String sessionId,
            Boolean active,
            int page,
            int size) {
        boolean targetActive = active == null || active;
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        String resolvedProjectId = hasText(projectId) ? projectId.trim() : null;
        String resolvedSessionId = hasText(sessionId) ? sessionId.trim() : null;
        return memoryRepository.findPaged(
                        userId,
                        targetActive,
                        Instant.now(),
                        scope,
                        resolvedProjectId,
                        resolvedSessionId,
                        org.springframework.data.domain.PageRequest.of(safePage, safeSize))
                .map(MemoryResponse::from);
    }

    @Transactional(readOnly = true)
    public MemoryExportResponse exportMemories(String userId, boolean includeInactive) {
        List<Memory> entities = includeInactive
                ? memoryRepository.findAllByUserIdOrderByImportanceDescUpdatedAtDesc(userId)
                : memoryRepository.findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId);
        Instant now = Instant.now();
        List<MemoryResponse> items = entities.stream()
                .filter(m -> includeInactive || !m.isExpired(now))
                .map(MemoryResponse::from)
                .toList();
        return new MemoryExportResponse(now, items.size(), items);
    }

    @Transactional
    public MemoryImportResponse importMemories(String userId, MemoryImportRequest request) {
        List<MemoryResponse> results = new java.util.ArrayList<>(request.memories().size());
        int imported = 0;
        int deduplicated = 0;
        for (CreateMemoryRequest item : request.memories()) {
            MemoryResponse saved = create(userId, item);
            results.add(saved);
            if (saved.deduplicated()) {
                deduplicated++;
            } else {
                imported++;
            }
        }
        return new MemoryImportResponse(request.memories().size(), imported, deduplicated, results);
    }

    @Transactional
    public ExpiredCleanupResponse deactivateExpired(String userId) {
        Instant now = Instant.now();
        List<Memory> activeMemories = memoryRepository.findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(userId);
        int count = 0;
        for (Memory memory : activeMemories) {
            if (memory.isExpired(now)) {
                memory.setActive(false);
                memoryRepository.save(memory);
                count++;
            }
        }
        return new ExpiredCleanupResponse(count);
    }

    @Transactional(readOnly = true)
    public MemoryResponse get(String userId, String memoryId) {
        return MemoryResponse.from(findOwnedMemory(userId, memoryId));
    }

    @Transactional(readOnly = true)
    public List<MemoryResponse> getHistory(String userId, String memoryId) {
        Memory start = findOwnedMemory(userId, memoryId);
        java.util.LinkedList<Memory> chain = new java.util.LinkedList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();

        Memory cursor = start;
        while (cursor != null && seen.size() < 50 && seen.add(cursor.getId())) {
            chain.addFirst(cursor);
            cursor = cursor.getPreviousVersion();
            if (cursor != null && !userId.equals(cursor.getUser().getId())) {
                break;
            }
        }

        String nextId = start.getSupersededById();
        while (nextId != null && seen.size() < 50 && seen.add(nextId)) {
            Memory next = memoryRepository.findByIdAndUserId(nextId, userId).orElse(null);
            if (next == null) {
                break;
            }
            chain.addLast(next);
            nextId = next.getSupersededById();
        }
        return chain.stream().map(MemoryResponse::from).toList();
    }

    @Transactional
    public MemoryResponse update(String userId, String memoryId, UpdateMemoryRequest request) {
        Instant now = Instant.now();
        if (request.expiresAt() != null && !request.expiresAt().isAfter(now)) {
            throw new BadRequestException("expiresAt must be in the future");
        }

        Memory current = findOwnedMemory(userId, memoryId);
        String nextTitle = current.getTitle();
        if (request.title() != null) {
            String trimmed = request.title().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("title must not be blank");
            }
            nextTitle = trimmed;
        }
        String nextContent = current.getContent();
        if (request.content() != null) {
            String trimmed = request.content().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("content must not be blank");
            }
            nextContent = trimmed;
        }

        boolean contentChanged = !Objects.equals(current.getTitle(), nextTitle)
                || !Objects.equals(current.getContent(), nextContent);

        if (contentChanged) {
            Memory nextVersion = new Memory(
                    current.getUser(),
                    current.getProject(),
                    current.getSession(),
                    current.getSourceConversation(),
                    current.getScope(),
                    request.category() != null ? request.category() : current.getCategory(),
                    nextTitle,
                    nextContent,
                    request.tags() != null ? trimToNull(request.tags()) : current.getTags(),
                    request.importance() != null ? request.importance() : current.getImportance());
            nextVersion.setSourceMessage(current.getSourceMessage());
            nextVersion.setPreviousVersion(current);
            nextVersion.setConfidence(request.confidence() != null ? request.confidence() : current.getConfidence());
            nextVersion.setExpiresAt(request.expiresAt() != null ? request.expiresAt() : current.getExpiresAt());
            nextVersion.setContentHash(computeContentHash(
                    nextVersion.getScope(),
                    nextVersion.getProject() != null ? nextVersion.getProject().getId() : null,
                    nextVersion.getSession() != null ? nextVersion.getSession().getId() : null,
                    nextTitle,
                    nextContent));

            Memory saved = memoryRepository.save(nextVersion);
            current.setActive(false);
            current.setSupersededById(saved.getId());
            memoryRepository.save(current);
            return MemoryResponse.from(saved, false, false);
        }

        if (request.category() != null) {
            current.setCategory(request.category());
        }
        if (request.tags() != null) {
            current.setTags(trimToNull(request.tags()));
        }
        if (request.importance() != null) {
            current.setImportance(request.importance());
        }
        if (request.confidence() != null) {
            current.setConfidence(request.confidence());
        }
        if (request.expiresAt() != null) {
            current.setExpiresAt(request.expiresAt());
        }
        if (request.active() != null) {
            current.setActive(request.active());
        }
        return MemoryResponse.from(memoryRepository.save(current));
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

    private Message findOwnedMessage(String userId, String messageId, Conversation expectedConversation) {
        Message message = messageRepository.findById(messageId)
                .filter(m -> m.getConversation().getUser().getId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Source message not found"));
        if (expectedConversation != null
                && !message.getConversation().getId().equals(expectedConversation.getId())) {
            throw new BadRequestException("Source message does not belong to sourceConversationId");
        }
        return message;
    }

    private Memory resolveSupersededMemory(
            String userId,
            String supersedesMemoryId,
            MemoryScope scope,
            String projectId,
            String sessionId,
            String title,
            Instant now) {
        if (hasText(supersedesMemoryId)) {
            return findOwnedMemory(userId, supersedesMemoryId);
        }
        List<Memory> sameTitle = memoryRepository
                .findAllByUserIdAndScopeAndTitleIgnoreCaseAndActiveTrue(userId, scope, title);
        for (Memory candidate : sameTitle) {
            if (candidate.isExpired(now)) {
                continue;
            }
            String candProjectId = candidate.getProject() != null ? candidate.getProject().getId() : null;
            String candSessionId = candidate.getSession() != null ? candidate.getSession().getId() : null;
            if (Objects.equals(projectId, candProjectId) && Objects.equals(sessionId, candSessionId)) {
                return candidate;
            }
        }
        return null;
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

    private String computeContentHash(
            MemoryScope scope, String projectId, String sessionId, String title, String content) {
        String canonical = scope.name() + "|"
                + Objects.toString(projectId, "") + "|"
                + Objects.toString(sessionId, "") + "|"
                + title.toLowerCase(Locale.ROOT) + "|"
                + content;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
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
