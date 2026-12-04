package com.omnimemory.project.dto;

import com.omnimemory.project.Project;
import java.time.Instant;

/**
 * Public API representation of a project.
 */
public record ProjectResponse(
        String id,
        String name,
        String description,
        boolean archived,
        Instant createdAt,
        Instant updatedAt) {

    public static ProjectResponse from(Project project) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.isArchived(),
                project.getCreatedAt(),
                project.getUpdatedAt());
    }
}
