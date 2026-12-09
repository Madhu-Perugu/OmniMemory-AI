package com.omnimemory.memory.dto;

import java.time.Instant;
import java.util.List;

/**
 * Portable JSON snapshot of a user's memories.
 */
public record MemoryExportResponse(
        Instant exportedAt,
        int count,
        List<MemoryResponse> memories) {
}
