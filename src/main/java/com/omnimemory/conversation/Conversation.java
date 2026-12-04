package com.omnimemory.conversation;

import com.omnimemory.common.model.BaseEntity;
import com.omnimemory.project.Project;
import com.omnimemory.session.Session;
import com.omnimemory.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Ordered dialogue thread owned by a user and optionally linked to a project and session.
 */
@Entity
@Table(
        name = "conversations",
        indexes = {
                @Index(name = "idx_conversations_user_id", columnList = "user_id"),
                @Index(name = "idx_conversations_project_id", columnList = "project_id"),
                @Index(name = "idx_conversations_session_id", columnList = "session_id")
        })
public class Conversation extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private Session session;

    @Column(length = 255)
    private String title;

    @Column(name = "external_thread_id", length = 255)
    private String externalThreadId;

    protected Conversation() {
    }

    public Conversation(User user, Project project, Session session, String title, String externalThreadId) {
        this.user = user;
        this.project = project;
        this.session = session;
        this.title = title;
        this.externalThreadId = externalThreadId;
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

    public Session getSession() {
        return session;
    }

    public void setSession(Session session) {
        this.session = session;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExternalThreadId() {
        return externalThreadId;
    }

    public void setExternalThreadId(String externalThreadId) {
        this.externalThreadId = externalThreadId;
    }
}
