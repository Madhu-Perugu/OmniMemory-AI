package com.omnimemory.conversation.dto;

import com.omnimemory.conversation.Conversation;
import java.time.Instant;

/**
 * Public API representation of a conversation thread.
 */
public record ConversationResponse(
        String id,
        String projectId,
        String sessionId,
        String title,
        String externalThreadId,
        Instant createdAt,
        Instant updatedAt) {

    public static ConversationResponse from(Conversation conversation) {
        return new ConversationResponse(
                conversation.getId(),
                conversation.getProject() != null ? conversation.getProject().getId() : null,
                conversation.getSession() != null ? conversation.getSession().getId() : null,
                conversation.getTitle(),
                conversation.getExternalThreadId(),
                conversation.getCreatedAt(),
                conversation.getUpdatedAt());
    }
}
