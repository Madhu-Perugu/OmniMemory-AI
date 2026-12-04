package com.omnimemory.memory.dto;

import com.omnimemory.conversation.dto.MessageResponse;
import java.util.List;

/**
 * Assembled context payload combining scoped memories and recent conversation messages.
 */
public record ContextResponse(
        String projectId,
        String sessionId,
        List<MemoryResponse> memories,
        List<MessageResponse> recentMessages,
        String formattedContext) {
}
