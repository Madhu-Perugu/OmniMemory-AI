package com.omnimemory.memory.dto;

import java.util.List;

/**
 * Summary of a batch memory import operation.
 */
public record MemoryImportResponse(
        int totalSubmitted,
        int imported,
        int deduplicated,
        List<MemoryResponse> memories) {
}
