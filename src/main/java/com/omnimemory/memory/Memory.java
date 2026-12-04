package com.omnimemory.memory;

import com.omnimemory.common.model.BaseEntity;
import com.omnimemory.conversation.Conversation;
import com.omnimemory.conversation.Message;
import com.omnimemory.project.Project;
import com.omnimemory.session.Session;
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
 * Distilled, reusable knowledge item scoped to a user, project, or session.
 */
@Entity
@Table(
        name = "memories",
        indexes = {
                @Index(name = "idx_memories_user_active", columnList = "user_id, active"),
                @Index(name = "idx_memories_project_id", columnList = "project_id"),
                @Index(name = "idx_memories_session_id", columnList = "session_id")
        })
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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_message_id")
    private Message sourceMessage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_version_id")
    private Memory previousVersion;

    @Column(name = "superseded_by_id", length = 36)
    private String supersededById;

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

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(length = 500)
    private String tags;

    @Column(nullable = false)
    private int importance = 3;

    @Column(nullable = false)
    private double confidence = 1.0;

    @Column(name = "expires_at")
    private Instant expiresAt;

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

    public Message getSourceMessage() {
        return sourceMessage;
    }

    public void setSourceMessage(Message sourceMessage) {
        this.sourceMessage = sourceMessage;
    }

    public Memory getPreviousVersion() {
        return previousVersion;
    }

    public void setPreviousVersion(Memory previousVersion) {
        this.previousVersion = previousVersion;
    }

    public String getSupersededById() {
        return supersededById;
    }

    public void setSupersededById(String supersededById) {
        this.supersededById = supersededById;
    }

    public String getContentHash() {
        return contentHash;
    }

    public void setContentHash(String contentHash) {
        this.contentHash = contentHash;
    }

    public double getConfidence() {
        return confidence;
    }

    public void setConfidence(double confidence) {
        this.confidence = confidence;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public boolean isExpired(Instant now) {
        return expiresAt != null && !expiresAt.isAfter(now);
    }

    public boolean isSuperseded() {
        return supersededById != null;
    }
}
