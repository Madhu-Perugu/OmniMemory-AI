package com.omnimemory.memory;

/**
 * Minimal abstraction for generating dense text embeddings for hybrid memory retrieval.
 */
public interface EmbeddingClient {

    /**
     * Generates an embedding vector for the given text, or returns an empty array if unavailable.
     */
    double[] embed(String text);
}
