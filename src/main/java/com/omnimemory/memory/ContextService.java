package com.omnimemory.memory;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.ConversationRepository;
import com.omnimemory.conversation.Message;
import com.omnimemory.conversation.MessageRepository;
import com.omnimemory.conversation.dto.MessageResponse;
import com.omnimemory.memory.dto.ContextResponse;
import com.omnimemory.memory.dto.ContextResponse.ContextMetadata;
import com.omnimemory.memory.dto.ContextResponse.ProjectSummary;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assembles AI-ready context from ranked memories and recent conversation messages within a character budget.
 */
@Service
public class ContextService {

    private final MemoryRetriever memoryRetriever;
    private final ProjectService projectService;
    private final SessionService sessionService;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private int defaultMaxChars = 8000;

    public ContextService(
            MemoryRetriever memoryRetriever,
            ProjectService projectService,
            SessionService sessionService,
            ConversationRepository conversationRepository,
            MessageRepository messageRepository) {
        this.memoryRetriever = memoryRetriever;
        this.projectService = projectService;
        this.sessionService = sessionService;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
    }

    @Value("${omnimemory.context.max-chars:8000}")
    void setDefaultMaxChars(int defaultMaxChars) {
        this.defaultMaxChars = defaultMaxChars;
    }

    @Transactional(readOnly = true)
    public ContextResponse assembleContext(
            String userId,
            String projectId,
            String sessionId,
            String query,
            int memoryLimit,
            int messageLimit) {
        return assembleContext(userId, projectId, sessionId, query, memoryLimit, messageLimit, defaultMaxChars);
    }

    @Transactional(readOnly = true)
    public ContextResponse assembleContext(
            String userId,
            String projectId,
            String sessionId,
            String query,
            int memoryLimit,
            int messageLimit,
            Integer maxChars) {
        Project project = hasText(projectId) ? projectService.findOwnedProject(userId, projectId) : null;
        Session session = hasText(sessionId) ? sessionService.findOwnedSession(userId, sessionId) : null;

        Project resolvedProject = resolveProject(project, session);
        String resolvedProjectId = resolvedProject != null ? resolvedProject.getId() : null;
        String resolvedSessionId = session != null ? session.getId() : null;

        int budget = maxChars != null ? Math.min(Math.max(maxChars, 200), 100_000) : defaultMaxChars;

        List<MemoryResponse> rankedMemories = memoryRetriever
                .retrieveRelevant(userId, resolvedProjectId, resolvedSessionId, query, memoryLimit)
                .stream()
                .map(MemoryResponse::from)
                .toList();

        List<MessageResponse> recentMessages = loadRecentMessages(
                userId, resolvedProjectId, resolvedSessionId, messageLimit);

        List<MemoryResponse> budgetedMemories = new ArrayList<>();
        List<MessageResponse> budgetedMessages = new ArrayList<>();
        String formatted = formatWithinBudget(rankedMemories, recentMessages, budget, budgetedMemories, budgetedMessages);

        ProjectSummary projectSummary = resolvedProject != null
                ? new ProjectSummary(resolvedProject.getId(), resolvedProject.getName(), resolvedProject.getDescription())
                : null;

        Set<String> sourceIds = new LinkedHashSet<>();
        Set<MemoryScope> scopes = new LinkedHashSet<>();
        for (MemoryResponse m : budgetedMemories) {
            scopes.add(m.scope());
            if (m.sourceConversationId() != null) {
                sourceIds.add(m.sourceConversationId());
            }
            if (m.sourceMessageId() != null) {
                sourceIds.add(m.sourceMessageId());
            }
        }
        for (MessageResponse msg : budgetedMessages) {
            sourceIds.add(msg.conversationId());
        }

        ContextMetadata metadata = new ContextMetadata(
                budgetedMemories.size(),
                budgetedMessages.size(),
                formatted.length(),
                budget);

        return new ContextResponse(
                resolvedProjectId,
                resolvedSessionId,
                projectSummary,
                budgetedMemories,
                budgetedMessages,
                List.copyOf(sourceIds),
                List.copyOf(scopes),
                metadata,
                formatted);
    }

    private Project resolveProject(Project project, Session session) {
        if (session != null && session.getProject() != null) {
            if (project != null && !project.getId().equals(session.getProject().getId())) {
                throw new BadRequestException("Session does not belong to the specified project");
            }
            return session.getProject();
        }
        return project;
    }

    private List<MessageResponse> loadRecentMessages(
            String userId, String projectId, String sessionId, int messageLimit) {
        int cappedLimit = Math.min(Math.max(messageLimit, 0), 100);
        if (cappedLimit == 0) {
            return List.of();
        }

        List<Conversation> conversations;
        if (sessionId != null) {
            conversations = conversationRepository.findAllByUserIdAndSessionIdOrderByCreatedAtDesc(userId, sessionId);
        } else if (projectId != null) {
            conversations = conversationRepository.findAllByUserIdAndProjectIdOrderByCreatedAtDesc(userId, projectId);
        } else {
            return List.of();
        }

        if (conversations.isEmpty()) {
            return List.of();
        }

        List<Message> allMessages = messageRepository
                .findAllByConversationIdOrderBySequenceNumberAsc(conversations.getFirst().getId());
        int start = Math.max(0, allMessages.size() - cappedLimit);
        return allMessages.subList(start, allMessages.size())
                .stream()
                .map(MessageResponse::from)
                .toList();
    }

    private String formatWithinBudget(
            List<MemoryResponse> memories,
            List<MessageResponse> messages,
            int budget,
            List<MemoryResponse> includedMemories,
            List<MessageResponse> includedMessages) {
        StringBuilder sb = new StringBuilder();
        if (!memories.isEmpty()) {
            sb.append("## Relevant Memories\n");
            for (MemoryResponse memory : memories) {
                String line = "- [" + memory.scope() + " | " + memory.category() + "] **"
                        + memory.title() + "**: " + memory.content() + '\n';
                if (sb.length() + line.length() > budget) {
                    break;
                }
                sb.append(line);
                includedMemories.add(memory);
            }
        }
        if (!messages.isEmpty()) {
            String header = (sb.isEmpty() ? "" : "\n") + "## Recent Conversation\n";
            if (sb.length() + header.length() <= budget) {
                sb.append(header);
                for (MessageResponse message : messages) {
                    String line = "- " + message.role() + ": " + message.content() + '\n';
                    if (sb.length() + line.length() > budget) {
                        break;
                    }
                    sb.append(line);
                    includedMessages.add(message);
                }
            }
        }
        return sb.toString().trim();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
