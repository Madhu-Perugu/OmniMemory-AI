package com.omnimemory.memory.dto;

import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryScope;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Request payload to store a new memory item.
 */
public record CreateMemoryRequest(
        @NotNull(message = "scope is required")
        MemoryScope scope,
        String projectId,
        String sessionId,
        String sourceConversationId,
        String sourceMessageId,
        String supersedesMemoryId,
        @NotNull(message = "category is required")
        MemoryCategory category,
        @NotBlank(message = "title is required")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,
        @NotBlank(message = "content is required")
        String content,
        @Size(max = 500, message = "tags must be at most 500 characters")
        String tags,
        @Min(value = 1, message = "importance must be between 1 and 5")
        @Max(value = 5, message = "importance must be between 1 and 5")
        Integer importance,
        @DecimalMin(value = "0.0", message = "confidence must be between 0.0 and 1.0")
        @DecimalMax(value = "1.0", message = "confidence must be between 0.0 and 1.0")
        Double confidence,
        Instant expiresAt) {

    public CreateMemoryRequest(
            MemoryScope scope,
            String projectId,
            String sessionId,
            String sourceConversationId,
            MemoryCategory category,
            String title,
            String content,
            String tags,
            Integer importance) {
        this(scope, projectId, sessionId, sourceConversationId, null, null,
                category, title, content, tags, importance, null, null);
    }
}
