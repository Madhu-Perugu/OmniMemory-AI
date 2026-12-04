package com.omnimemory.project;

import com.omnimemory.common.model.BaseEntity;
import com.omnimemory.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Logical workspace or codebase used to scope sessions, conversations, and memories.
 */
@Entity
@Table(
        name = "projects",
        indexes = {
                @Index(name = "idx_projects_user_id", columnList = "user_id")
        })
public class Project extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private boolean archived = false;

    protected Project() {
    }

    public Project(User user, String name, String description) {
        this.user = user;
        this.name = name;
        this.description = description;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
