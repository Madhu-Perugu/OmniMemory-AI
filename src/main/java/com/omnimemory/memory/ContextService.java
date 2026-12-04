package com.omnimemory.memory;

import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.ConversationRepository;
import com.omnimemory.conversation.Message;
import com.omnimemory.conversation.MessageRepository;
import com.omnimemory.conversation.dto.MessageResponse;
import com.omnimemory.memory.dto.ContextResponse;
import com.omnimemory.memory.dto.MemoryResponse;
import com.omnimemory.project.Project;
import com.omnimemory.project.ProjectService;
import com.omnimemory.session.Session;
import com.omnimemory.session.SessionService;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Assembles AI-ready context from scoped memories and recent conversation messages.
 */
@Service
public class ContextService {

    private final MemoryRetriever memoryRetriever;
    private final ProjectService projectService;
    private final SessionService sessionService;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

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

    @Transactional(readOnly = true)
    public ContextResponse assembleContext(
            String userId,
            String projectId,
            String sessionId,
            String query,
            int memoryLimit,
            int messageLimit) {
        Project project = hasText(projectId) ? projectService.findOwnedProject(userId, projectId) : null;
        Session session = hasText(sessionId) ? sessionService.findOwnedSession(userId, sessionId) : null;

        String resolvedProjectId = resolveProjectId(project, session);
        String resolvedSessionId = session != null ? session.getId() : null;

        List<MemoryResponse> memories = memoryRetriever
                .retrieveRelevant(userId, resolvedProjectId, resolvedSessionId, query, memoryLimit)
                .stream()
                .map(MemoryResponse::from)
                .toList();

        List<MessageResponse> recentMessages = loadRecentMessages(
                userId, resolvedProjectId, resolvedSessionId, messageLimit);

        String formatted = formatContext(memories, recentMessages);
        return new ContextResponse(resolvedProjectId, resolvedSessionId, memories, recentMessages, formatted);
    }

    private String resolveProjectId(Project project, Session session) {
        if (session != null && session.getProject() != null) {
            if (project != null && !project.getId().equals(session.getProject().getId())) {
                throw new BadRequestException("Session does not belong to the specified project");
            }
            return session.getProject().getId();
        }
        return project != null ? project.getId() : null;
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

    private String formatContext(List<MemoryResponse> memories, List<MessageResponse> recentMessages) {
        StringBuilder sb = new StringBuilder();
        if (!memories.isEmpty()) {
            sb.append("## Relevant Memories\n");
            for (MemoryResponse memory : memories) {
                sb.append("- [")
                        .append(memory.scope())
                        .append(" | ")
                        .append(memory.category())
                        .append("] **")
                        .append(memory.title())
                        .append("**: ")
                        .append(memory.content())
                        .append('\n');
            }
        }
        if (!recentMessages.isEmpty()) {
            if (!sb.isEmpty()) {
                sb.append('\n');
            }
            sb.append("## Recent Conversation\n");
            for (MessageResponse message : recentMessages) {
                sb.append("- ")
                        .append(message.role())
                        .append(": ")
                        .append(message.content())
                        .append('\n');
            }
        }
        return sb.toString().trim();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
