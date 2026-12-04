package com.omnimemory.project.dto;

import jakarta.validation.constraints.Size;

/**
 * Partial update payload for an existing project.
 */
public record UpdateProjectRequest(
        @Size(max = 120, message = "name must be at most 120 characters")
        String name,
        @Size(max = 1000, message = "description must be at most 1000 characters")
        String description,
        Boolean archived) {
}
