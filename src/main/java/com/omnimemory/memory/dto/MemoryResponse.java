package com.omnimemory.memory.dto;

import com.omnimemory.memory.Memory;
import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryScope;
import java.time.Instant;

/**
 * Public API representation of a stored memory item.
 */
public record MemoryResponse(
        String id,
        MemoryScope scope,
        String projectId,
        String sessionId,
        String sourceConversationId,
        String sourceMessageId,
        String previousVersionId,
        String supersededById,
        MemoryCategory category,
        String title,
        String content,
        String tags,
        int importance,
        double confidence,
        Instant expiresAt,
        boolean active,
        boolean deduplicated,
        boolean conflictDetected,
        Instant createdAt,
        Instant updatedAt) {

    public static MemoryResponse from(Memory memory) {
        return from(memory, false, false);
    }

    public static MemoryResponse from(Memory memory, boolean deduplicated, boolean conflictDetected) {
        return new MemoryResponse(
                memory.getId(),
                memory.getScope(),
                memory.getProject() != null ? memory.getProject().getId() : null,
                memory.getSession() != null ? memory.getSession().getId() : null,
                memory.getSourceConversation() != null ? memory.getSourceConversation().getId() : null,
                memory.getSourceMessage() != null ? memory.getSourceMessage().getId() : null,
                memory.getPreviousVersion() != null ? memory.getPreviousVersion().getId() : null,
                memory.getSupersededById(),
                memory.getCategory(),
                memory.getTitle(),
                memory.getContent(),
                memory.getTags(),
                memory.getImportance(),
                memory.getConfidence(),
                memory.getExpiresAt(),
                memory.isActive(),
                deduplicated,
                conflictDetected,
                memory.getCreatedAt(),
                memory.getUpdatedAt());
    }
}
