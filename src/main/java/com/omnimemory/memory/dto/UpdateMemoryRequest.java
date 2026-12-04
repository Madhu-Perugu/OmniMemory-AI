package com.omnimemory.memory.dto;

import com.omnimemory.memory.MemoryCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * Partial update payload for an existing memory item.
 */
public record UpdateMemoryRequest(
        MemoryCategory category,
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,
        String content,
        @Size(max = 500, message = "tags must be at most 500 characters")
        String tags,
        @Min(value = 1, message = "importance must be between 1 and 5")
        @Max(value = 5, message = "importance must be between 1 and 5")
        Integer importance,
        Boolean active) {
}
