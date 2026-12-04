package com.omnimemory.memory.dto;

import com.omnimemory.memory.MemoryCategory;
import com.omnimemory.memory.MemoryScope;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request payload to store a new memory item.
 */
public record CreateMemoryRequest(
        @NotNull(message = "scope is required")
        MemoryScope scope,
        String projectId,
        String sessionId,
        String sourceConversationId,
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
        Integer importance) {
}
