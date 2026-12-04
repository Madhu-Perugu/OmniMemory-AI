package com.omnimemory.user.dto;

import java.time.Instant;

/**
 * Public profile representation of the currently authenticated user.
 */
public record UserProfileResponse(
        String id,
        String username,
        String email,
        boolean active,
        Instant createdAt) {
}
