package com.omnimemory.memory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Batch payload to import memories into the authenticated user's account.
 */
public record MemoryImportRequest(
        @NotEmpty(message = "memories must not be empty")
        @Size(max = 500, message = "at most 500 memories may be imported per request")
        List<@Valid CreateMemoryRequest> memories) {
}
