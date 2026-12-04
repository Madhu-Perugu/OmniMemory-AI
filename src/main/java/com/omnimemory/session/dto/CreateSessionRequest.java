package com.omnimemory.session.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to start a new AI working session.
 */
public record CreateSessionRequest(
        String projectId,
        @NotBlank(message = "clientPlatform is required")
        @Size(max = 64, message = "clientPlatform must be at most 64 characters")
        String clientPlatform) {
}
