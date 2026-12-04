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
        MemoryCategory category,
        String title,
        String content,
        String tags,
        int importance,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static MemoryResponse from(Memory memory) {
        return new MemoryResponse(
                memory.getId(),
                memory.getScope(),
                memory.getProject() != null ? memory.getProject().getId() : null,
                memory.getSession() != null ? memory.getSession().getId() : null,
                memory.getSourceConversation() != null ? memory.getSourceConversation().getId() : null,
                memory.getCategory(),
                memory.getTitle(),
                memory.getContent(),
                memory.getTags(),
                memory.getImportance(),
                memory.isActive(),
                memory.getCreatedAt(),
                memory.getUpdatedAt());
    }
}
