package com.omnimemory.project.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to create a new project.
 */
public record CreateProjectRequest(
        @NotBlank(message = "name is required")
        @Size(max = 120, message = "name must be at most 120 characters")
        String name,
        @Size(max = 1000, message = "description must be at most 1000 characters")
        String description) {
}
