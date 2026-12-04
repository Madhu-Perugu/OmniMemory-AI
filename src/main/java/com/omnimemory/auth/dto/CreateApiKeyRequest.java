package com.omnimemory.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Request payload to issue a new API key for the authenticated user.
 */
public record CreateApiKeyRequest(
        @NotBlank(message = "label is required")
        @Size(max = 100, message = "label must be at most 100 characters")
        String label,
        Instant expiresAt) {
}
