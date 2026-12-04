package com.omnimemory.auth.dto;

import java.time.Instant;

/**
 * Returned once when an API key is created or rotated; contains the plaintext key.
 */
public record ApiKeyCreatedResponse(
        String id,
        String label,
        String keyPrefix,
        String apiKey,
        Instant expiresAt,
        Instant createdAt) {
}
