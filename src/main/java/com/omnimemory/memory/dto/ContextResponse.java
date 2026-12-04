package com.omnimemory.memory.dto;

import com.omnimemory.conversation.dto.MessageResponse;
import com.omnimemory.memory.MemoryScope;
import java.util.List;

/**
 * Assembled context payload combining ranked memories, recent messages, project metadata, and budget info.
 */
public record ContextResponse(
        String projectId,
        String sessionId,
        ProjectSummary project,
        List<MemoryResponse> memories,
        List<MessageResponse> recentMessages,
        List<String> sourceIds,
        List<MemoryScope> scopesIncluded,
        ContextMetadata metadata,
        String formattedContext) {

    public record ProjectSummary(String id, String name, String description) {
    }

    public record ContextMetadata(
            int memoryCount,
            int messageCount,
            int charactersUsed,
            int budgetChars) {
    }
}
