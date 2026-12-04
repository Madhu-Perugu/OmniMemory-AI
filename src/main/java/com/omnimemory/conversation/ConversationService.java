package com.omnimemory.conversation;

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
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages conversation threads and ordered message logging with user isolation.
 */
@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserService userService;
    private final ProjectService projectService;
    private final SessionService sessionService;

    public ConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            UserService userService,
            ProjectService projectService,
            SessionService sessionService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userService = userService;
        this.projectService = projectService;
        this.sessionService = sessionService;
    }

    @Transactional
    public ConversationResponse create(String userId, CreateConversationRequest request) {
        User user = userService.findActiveUser(userId);
        Project project = hasText(request.projectId())
                ? projectService.findOwnedProject(userId, request.projectId())
                : null;
        Session session = hasText(request.sessionId())
                ? sessionService.findOwnedSession(userId, request.sessionId())
                : null;

        if (session != null && session.getProject() != null) {
            if (project != null && !project.getId().equals(session.getProject().getId())) {
                throw new BadRequestException("Session does not belong to the specified project");
            }
            if (project == null) {
                project = session.getProject();
            }
        }

        Conversation conversation = new Conversation(
                user,
                project,
                session,
                trimToNull(request.title()),
                trimToNull(request.externalThreadId()));
        return ConversationResponse.from(conversationRepository.save(conversation));
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> list(String userId, String projectId, String sessionId) {
        List<Conversation> conversations;
        if (hasText(sessionId)) {
            conversations = conversationRepository.findAllByUserIdAndSessionIdOrderByCreatedAtDesc(userId, sessionId);
        } else if (hasText(projectId)) {
            conversations = conversationRepository.findAllByUserIdAndProjectIdOrderByCreatedAtDesc(userId, projectId);
        } else {
            conversations = conversationRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        }
        return conversations.stream().map(ConversationResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ConversationResponse get(String userId, String conversationId) {
        return ConversationResponse.from(findOwnedConversation(userId, conversationId));
    }

    @Transactional
    public MessageResponse appendMessage(
            String userId, String conversationId, AppendMessageRequest request) {
        Conversation conversation = findOwnedConversation(userId, conversationId);
        int nextSequence = messageRepository
                .findTopByConversationIdOrderBySequenceNumberDesc(conversation.getId())
                .map(last -> last.getSequenceNumber() + 1)
                .orElse(1);

        Message saved = messageRepository.save(
                new Message(conversation, request.role(), request.content(), nextSequence));
        return MessageResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<MessageResponse> listMessages(
            String userId, String conversationId, int page, int size) {
        Conversation conversation = findOwnedConversation(userId, conversationId);
        int clampedSize = Math.min(Math.max(size, 1), 200);
        int clampedPage = Math.max(page, 0);
        return messageRepository
                .findAllByConversationIdOrderBySequenceNumberAsc(
                        conversation.getId(), PageRequest.of(clampedPage, clampedSize))
                .getContent()
                .stream()
                .map(MessageResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Conversation findOwnedConversation(String userId, String conversationId) {
        return conversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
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
