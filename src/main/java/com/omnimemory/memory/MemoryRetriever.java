package com.omnimemory.memory;

import java.util.List;

/**
 * Abstraction for retrieving relevant memories for context assembly.
 * Allows swapping keyword/SQLite retrieval for hybrid or vector retrieval in future phases.
 */
public interface MemoryRetriever {

    List<Memory> retrieveRelevant(
            String userId,
            String projectId,
            String sessionId,
            String query,
            int limit);
}
