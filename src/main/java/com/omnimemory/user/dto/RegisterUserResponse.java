package com.omnimemory.user.dto;

import java.time.Instant;

/**
 * Returned once upon registration; includes the plaintext API key that is not stored or shown again.
 */
public record RegisterUserResponse(
        String id,
        String username,
        String email,
        String apiKey,
        Instant createdAt) {
}
