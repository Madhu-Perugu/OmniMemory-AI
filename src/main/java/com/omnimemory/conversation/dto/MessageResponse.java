package com.omnimemory.conversation.dto;

import com.omnimemory.conversation.Message;
import com.omnimemory.conversation.MessageRole;
import java.time.Instant;

/**
 * Public API representation of a conversation message.
 */
public record MessageResponse(
        String id,
        String conversationId,
        MessageRole role,
        String content,
        int sequenceNumber,
        Instant createdAt) {

    public static MessageResponse from(Message message) {
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                message.getRole(),
                message.getContent(),
                message.getSequenceNumber(),
                message.getCreatedAt());
    }
}
