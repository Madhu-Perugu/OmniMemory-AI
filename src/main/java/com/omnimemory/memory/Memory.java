package com.omnimemory.memory;

import com.omnimemory.common.model.BaseEntity;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.project.Project;
import com.omnimemory.session.Session;
import com.omnimemory.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Distilled, reusable knowledge item scoped to a user, project, or session.
 */
@Entity
@Table(name = "memories")
public class Memory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private Session session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_conversation_id")
    private Conversation sourceConversation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemoryScope scope;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemoryCategory category;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(length = 500)
    private String tags;

    @Column(nullable = false)
    private int importance = 3;

    @Column(nullable = false)
    private boolean active = true;

    protected Memory() {
    }

    public Memory(
            User user,
            Project project,
            Session session,
            Conversation sourceConversation,
            MemoryScope scope,
            MemoryCategory category,
            String title,
            String content,
            String tags,
            int importance) {
        this.user = user;
        this.project = project;
        this.session = session;
        this.sourceConversation = sourceConversation;
        this.scope = scope;
        this.category = category;
        this.title = title;
        this.content = content;
        this.tags = tags;
        this.importance = importance;
    }

    public User getUser() {
        return user;
    }

    public Project getProject() {
        return project;
    }

    public Session getSession() {
        return session;
    }

    public Conversation getSourceConversation() {
        return sourceConversation;
    }

    public MemoryScope getScope() {
        return scope;
    }

    public MemoryCategory getCategory() {
        return category;
    }

    public void setCategory(MemoryCategory category) {
        this.category = category;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }

    public int getImportance() {
        return importance;
    }

    public void setImportance(int importance) {
        this.importance = importance;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
