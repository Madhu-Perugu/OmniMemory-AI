package com.omnimemory.session.dto;

import com.omnimemory.session.Session;
import com.omnimemory.session.SessionStatus;
import java.time.Instant;

/**
 * Public API representation of a session.
 */
public record SessionResponse(
        String id,
        String projectId,
        String clientPlatform,
        SessionStatus status,
        Instant startedAt,
        Instant endedAt) {

    public static SessionResponse from(Session session) {
        return new SessionResponse(
                session.getId(),
                session.getProject() != null ? session.getProject().getId() : null,
                session.getClientPlatform(),
                session.getStatus(),
                session.getStartedAt(),
                session.getEndedAt());
    }
}
