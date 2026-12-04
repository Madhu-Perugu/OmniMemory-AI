package com.omnimemory.conversation.dto;

import jakarta.validation.constraints.Size;

/**
 * Request payload to create a conversation thread.
 */
public record CreateConversationRequest(
        String projectId,
        String sessionId,
        @Size(max = 255, message = "title must be at most 255 characters")
        String title,
        @Size(max = 255, message = "externalThreadId must be at most 255 characters")
        String externalThreadId) {
}
