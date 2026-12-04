package com.omnimemory.auth.dto;

import com.omnimemory.auth.ApiKey;
import java.time.Instant;

/**
 * Safe metadata view of an API key (never exposes raw keys or hashes).
 */
public record ApiKeySummaryResponse(
        String id,
        String label,
        String keyPrefix,
        boolean revoked,
        Instant lastUsedAt,
        Instant expiresAt,
        Instant createdAt) {

    public static ApiKeySummaryResponse from(ApiKey apiKey) {
        return new ApiKeySummaryResponse(
                apiKey.getId(),
                apiKey.getLabel(),
                apiKey.getKeyPrefix(),
                apiKey.isRevoked(),
                apiKey.getLastUsedAt(),
                apiKey.getExpiresAt(),
                apiKey.getCreatedAt());
    }
}
