package com.omnimemory.mcp;

import com.omnimemory.auth.ApiKey;
import com.omnimemory.auth.ApiKeyHasher;
import com.omnimemory.auth.ApiKeyRepository;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.UnauthorizedException;
import com.omnimemory.memory.ContextService;
import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryScope;
import com.omnimemory.memory.MemoryService;
import com.omnimemory.memory.dto.ContextResponse;
import com.omnimemory.memory.dto.CreateMemoryRequest;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.memory.dto.UpdateMemoryRequest;
import com.omnimemory.project.ProjectService;
import com.omnimemory.project.dto.CreateProjectRequest;
import com.omnimemory.project.dto.ProjectResponse;
import com.omnimemory.session.SessionService;
import com.omnimemory.session.SessionStatus;
import com.omnimemory.session.dto.CreateSessionRequest;
import com.omnimemory.session.dto.SessionResponse;
import com.omnimemory.user.User;
import com.omnimemory.user.UserRepository;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.mcp.McpToolUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * MCP tool adapter exposing OmniMemory's {@link MemoryService} and {@link ContextService}
 * to external MCP-compatible AI clients using {@link ToolContext} / {@code McpTransportContext}.
 */
@Service
public class OmniMemoryMcpTools {

    private final MemoryService memoryService;
    private final ContextService contextService;
    private final ProjectService projectService;
    private final SessionService sessionService;
    private final ApiKeyRepository apiKeyRepository;
    private final UserRepository userRepository;
    private final ApiKeyHasher apiKeyHasher;
    private final boolean stdioEnabled;
    private final String stdioApiKey;

    public OmniMemoryMcpTools(MemoryService memoryService, ContextService contextService) {
        this(memoryService, contextService, null, null, null, null, null, false, "");
    }

    public OmniMemoryMcpTools(
            MemoryService memoryService,
            ContextService contextService,
            ProjectService projectService,
            SessionService sessionService) {
        this(memoryService, contextService, projectService, sessionService, null, null, null, false, "");
    }

    @Autowired
    public OmniMemoryMcpTools(
            MemoryService memoryService,
            ContextService contextService,
            ProjectService projectService,
            SessionService sessionService,
            ApiKeyRepository apiKeyRepository,
            UserRepository userRepository,
            ApiKeyHasher apiKeyHasher,
            @Value("${spring.ai.mcp.server.stdio:false}") boolean stdioEnabled,
            @Value("${omnimemory.mcp.stdio-api-key:${OMNIMEMORY_API_KEY:}}") String stdioApiKey) {
        this.memoryService = memoryService;
        this.contextService = contextService;
        this.projectService = projectService;
        this.sessionService = sessionService;
        this.apiKeyRepository = apiKeyRepository;
        this.userRepository = userRepository;
        this.apiKeyHasher = apiKeyHasher;
        this.stdioEnabled = stdioEnabled;
        this.stdioApiKey = stdioApiKey != null ? stdioApiKey.trim() : "";
    }

    public record SearchMemoriesResult(List<MemoryResponse> memories, int totalReturned) {
    }

    public record ListMemoriesResult(List<MemoryResponse> memories, int page, int size, int total) {
    }

    public record DeleteMemoryResult(String memoryId, boolean deactivated) {
    }

    public record ListProjectsResult(List<ProjectResponse> projects, int totalReturned) {
    }

    public record ListSessionsResult(List<SessionResponse> sessions, int totalReturned) {
    }

    public record MemoryHistoryResult(String memoryId, List<MemoryResponse> versions, int totalVersions) {
    }

    @Tool(
            name = "search_memories",
            description = "Search active, non-expired memories for the authenticated user across GLOBAL, PROJECT, and SESSION scopes.")
    public SearchMemoriesResult searchMemories(
            @ToolParam(required = false, description = "Keyword filter across title, content, and tags") String query,
            @ToolParam(required = false, description = "Scope: GLOBAL, PROJECT, or SESSION") MemoryScope scope,
            @ToolParam(required = false, description = "Project ID filter") String projectId,
            @ToolParam(required = false, description = "Session ID filter") String sessionId,
            @ToolParam(required = false, description = "Category: PREFERENCE, DECISION, FACT, or TASK") MemoryCategory category,
            @ToolParam(required = false, description = "Maximum memories to return (1-100, default 20)") Integer limit,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        int cappedLimit = limit != null ? Math.min(Math.max(limit, 1), 100) : 20;
        List<MemoryResponse> all = memoryService.search(userId, scope, projectId, sessionId, category, query, true);
        List<MemoryResponse> sliced = all.size() > cappedLimit ? all.subList(0, cappedLimit) : all;
        return new SearchMemoriesResult(sliced, sliced.size());
    }

    @Tool(
            name = "save_memory",
            description = "Save a reusable memory with automatic deduplication, conflict detection, versioning, and optional expiration.")
    public MemoryResponse saveMemory(
            @ToolParam(description = "Memory content to store") String content,
            @ToolParam(description = "Memory scope: GLOBAL, PROJECT, or SESSION") MemoryScope scope,
            @ToolParam(required = false, description = "Short title; derived from content if omitted") String title,
            @ToolParam(required = false, description = "Category: PREFERENCE, DECISION, FACT, or TASK (default FACT)") MemoryCategory category,
            @ToolParam(required = false, description = "Project ID (required for PROJECT scope)") String projectId,
            @ToolParam(required = false, description = "Session ID (required for SESSION scope)") String sessionId,
            @ToolParam(required = false, description = "Importance from 1 to 5 (default 3)") Integer importance,
            @ToolParam(required = false, description = "Confidence from 0.0 to 1.0 (default 1.0)") Double confidence,
            @ToolParam(required = false, description = "Comma-separated tags") String tags,
            @ToolParam(required = false, description = "ISO-8601 expiration timestamp in the future") String expiresAt,
            @ToolParam(required = false, description = "Source conversation ID") String sourceConversationId,
            @ToolParam(required = false, description = "Source message ID") String sourceMessageId,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (content == null || content.isBlank()) {
            throw new BadRequestException("content is required");
        }
        if (scope == null) {
            throw new BadRequestException("scope is required");
        }
        String resolvedTitle = (title != null && !title.isBlank()) ? title.trim() : deriveTitle(content);
        MemoryCategory resolvedCategory = category != null ? category : MemoryCategory.FACT;
        Instant parsedExpiresAt = parseInstant(expiresAt);

        CreateMemoryRequest request = new CreateMemoryRequest(
                scope,
                projectId,
                sessionId,
                sourceConversationId,
                sourceMessageId,
                null,
                resolvedCategory,
                resolvedTitle,
                content,
                tags,
                importance,
                confidence,
                parsedExpiresAt);
        return memoryService.create(userId, request);
    }

    @Tool(
            name = "get_context",
            description = "Retrieve ranked memories (SESSION > PROJECT > GLOBAL), recent conversation messages, and formatted context within a character budget.")
    public ContextResponse getContext(
            @ToolParam(required = false, description = "Optional keyword query") String query,
            @ToolParam(required = false, description = "Project ID") String projectId,
            @ToolParam(required = false, description = "Session ID") String sessionId,
            @ToolParam(required = false, description = "Maximum memories (default 20)") Integer memoryLimit,
            @ToolParam(required = false, description = "Maximum recent messages (default 10)") Integer messageLimit,
            @ToolParam(required = false, description = "Character budget (default 8000)") Integer maxChars,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        int memLimit = memoryLimit != null ? memoryLimit : 20;
        int msgLimit = messageLimit != null ? messageLimit : 10;
        return contextService.assembleContext(userId, projectId, sessionId, query, memLimit, msgLimit, maxChars);
    }

    @Tool(
            name = "list_memories",
            description = "List memories for the authenticated user with optional scope, project, session, active status, and pagination.")
    public ListMemoriesResult listMemories(
            @ToolParam(required = false, description = "Scope: GLOBAL, PROJECT, or SESSION") MemoryScope scope,
            @ToolParam(required = false, description = "Project ID filter") String projectId,
            @ToolParam(required = false, description = "Session ID filter") String sessionId,
            @ToolParam(required = false, description = "Filter by active status (default true)") Boolean active,
            @ToolParam(required = false, description = "Zero-based page index (default 0)") Integer page,
            @ToolParam(required = false, description = "Page size (1-100, default 20)") Integer size,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        int safePage = page != null ? Math.max(page, 0) : 0;
        int safeSize = size != null ? Math.min(Math.max(size, 1), 100) : 20;
        org.springframework.data.domain.Page<MemoryResponse> result =
                memoryService.listPaged(userId, scope, projectId, sessionId, active, safePage, safeSize);
        return new ListMemoriesResult(
                result.getContent(), safePage, safeSize, Math.toIntExact(result.getTotalElements()));
    }

    @Tool(
            name = "update_memory",
            description = "Update an existing user-owned memory (creates a new version when title or content changes).")
    public MemoryResponse updateMemory(
            @ToolParam(description = "ID of the memory to update") String memoryId,
            @ToolParam(required = false, description = "Updated title") String title,
            @ToolParam(required = false, description = "Updated content") String content,
            @ToolParam(required = false, description = "Updated category") MemoryCategory category,
            @ToolParam(required = false, description = "Updated comma-separated tags") String tags,
            @ToolParam(required = false, description = "Updated importance (1-5)") Integer importance,
            @ToolParam(required = false, description = "Updated confidence (0.0-1.0)") Double confidence,
            @ToolParam(required = false, description = "Updated ISO-8601 expiration timestamp") String expiresAt,
            @ToolParam(required = false, description = "Updated active flag") Boolean active,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (memoryId == null || memoryId.isBlank()) {
            throw new BadRequestException("memoryId is required");
        }
        UpdateMemoryRequest request = new UpdateMemoryRequest(
                category,
                title,
                content,
                tags,
                importance,
                confidence,
                parseInstant(expiresAt),
                active);
        return memoryService.update(userId, memoryId, request);
    }

    @Tool(
            name = "delete_memory",
            description = "Soft-deactivate an existing user-owned memory (preserves history).")
    public DeleteMemoryResult deleteMemory(
            @ToolParam(description = "ID of the memory to deactivate") String memoryId,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (memoryId == null || memoryId.isBlank()) {
            throw new BadRequestException("memoryId is required");
        }
        memoryService.deactivate(userId, memoryId);
        return new DeleteMemoryResult(memoryId, true);
    }

    @Tool(
            name = "list_projects",
            description = "List projects owned by the authenticated user so you can discover projectId values.")
    public ListProjectsResult listProjects(
            @ToolParam(required = false, description = "Optional filter by archived status") Boolean archived,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        List<ProjectResponse> projects = projectService.list(userId, archived);
        return new ListProjectsResult(projects, projects.size());
    }

    @Tool(
            name = "create_project",
            description = "Create a new project for the authenticated user.")
    public ProjectResponse createProject(
            @ToolParam(description = "Project name (1-120 characters)") String name,
            @ToolParam(required = false, description = "Optional project description") String description,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (name == null || name.isBlank()) {
            throw new BadRequestException("name is required");
        }
        return projectService.create(userId, new CreateProjectRequest(name, description));
    }

    @Tool(
            name = "list_sessions",
            description = "List AI working sessions owned by the authenticated user to discover sessionId values.")
    public ListSessionsResult listSessions(
            @ToolParam(required = false, description = "Optional project ID filter") String projectId,
            @ToolParam(required = false, description = "Optional status filter: ACTIVE or CLOSED") SessionStatus status,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        List<SessionResponse> sessions = sessionService.list(userId, projectId, status);
        return new ListSessionsResult(sessions, sessions.size());
    }

    @Tool(
            name = "create_session",
            description = "Start a new AI working session for the authenticated user, optionally linked to a project.")
    public SessionResponse createSession(
            @ToolParam(required = false, description = "Optional project ID to associate with the session") String projectId,
            @ToolParam(description = "Client platform identifier (e.g. cursor, claude-desktop)") String clientPlatform,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (clientPlatform == null || clientPlatform.isBlank()) {
            throw new BadRequestException("clientPlatform is required");
        }
        return sessionService.create(userId, new CreateSessionRequest(projectId, clientPlatform));
    }

    @Tool(
            name = "close_session",
            description = "Close an active AI working session owned by the authenticated user.")
    public SessionResponse closeSession(
            @ToolParam(description = "ID of the session to close") String sessionId,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (sessionId == null || sessionId.isBlank()) {
            throw new BadRequestException("sessionId is required");
        }
        return sessionService.close(userId, sessionId);
    }

    @Tool(
            name = "get_memory_history",
            description = "Retrieve the chronological version history of an owned memory (oldest to newest).")
    public MemoryHistoryResult getMemoryHistory(
            @ToolParam(description = "ID of any version in the memory lineage") String memoryId,
            ToolContext toolContext) {
        String userId = requireUserId(toolContext);
        if (memoryId == null || memoryId.isBlank()) {
            throw new BadRequestException("memoryId is required");
        }
        List<MemoryResponse> versions = memoryService.getHistory(userId, memoryId);
        return new MemoryHistoryResult(memoryId, versions, versions.size());
    }

    private String requireUserId(ToolContext toolContext) {
        return McpToolUtils.getMcpExchange(toolContext)
                .map(McpSyncServerExchange::transportContext)
                .map(ctx -> ctx.get(McpServerConfig.USER_PRINCIPAL_KEY))
                .filter(UserPrincipal.class::isInstance)
                .map(UserPrincipal.class::cast)
                .map(UserPrincipal::userId)
                .orElseGet(this::resolveStdioUserId);
    }

    private String resolveStdioUserId() {
        if (!stdioEnabled || stdioApiKey.isEmpty()
                || apiKeyRepository == null || userRepository == null || apiKeyHasher == null) {
            throw new UnauthorizedException("Authentication required");
        }
        String keyHash = apiKeyHasher.hash(stdioApiKey);
        Instant now = Instant.now();
        return apiKeyRepository.findActiveByKeyHash(keyHash)
                .filter(key -> !key.isExpired(now))
                .map(ApiKey::getUser)
                .map(User::getId)
                .or(() -> userRepository.findByApiKeyHashAndActiveTrue(keyHash).map(User::getId))
                .orElseThrow(() -> new UnauthorizedException("Invalid API key"));
    }

    private String deriveTitle(String content) {
        String normalized = content.trim().replaceAll("\\s+", " ");
        return normalized.length() <= 60 ? normalized : normalized.substring(0, 57) + "...";
    }

    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("expiresAt must be a valid ISO-8601 timestamp");
        }
    }
}
