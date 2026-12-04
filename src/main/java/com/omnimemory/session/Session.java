package com.omnimemory.session;

import com.omnimemory.common.model.BaseEntity;
import com.omnimemory.project.Project;
import com.omnimemory.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Represents a working interaction window with an AI platform or coding agent.
 */
@Entity
@Table(
        name = "sessions",
        indexes = {
                @Index(name = "idx_sessions_user_id", columnList = "user_id"),
                @Index(name = "idx_sessions_project_id", columnList = "project_id")
        })
public class Session extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @Column(name = "client_platform", nullable = false, length = 64)
    private String clientPlatform;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionStatus status = SessionStatus.ACTIVE;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    protected Session() {
    }

    public Session(User user, Project project, String clientPlatform) {
        this.user = user;
        this.project = project;
        this.clientPlatform = clientPlatform;
        this.status = SessionStatus.ACTIVE;
        this.startedAt = Instant.now();
    }

    public User getUser() {
        return user;
    }

    public Project getProject() {
        return project;
    }

    public void setProject(Project project) {
        this.project = project;
    }

    public String getClientPlatform() {
        return clientPlatform;
    }

    public SessionStatus getStatus() {
        return status;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void close() {
        this.status = SessionStatus.CLOSED;
        this.endedAt = Instant.now();
    }
}
