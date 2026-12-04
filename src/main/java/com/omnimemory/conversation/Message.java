package com.omnimemory.conversation;

import com.omnimemory.common.model.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Individual turn inside a {@link Conversation}, ordered by {@code sequenceNumber}.
 */
@Entity
@Table(
        name = "messages",
        indexes = {
                @Index(name = "idx_messages_conv_seq", columnList = "conversation_id, sequence_number")
        })
public class Message extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "conversation_id", nullable = false)
    private Conversation conversation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageRole role;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "sequence_number", nullable = false)
    private int sequenceNumber;

    protected Message() {
    }

    public Message(Conversation conversation, MessageRole role, String content, int sequenceNumber) {
        this.conversation = conversation;
        this.role = role;
        this.content = content;
        this.sequenceNumber = sequenceNumber;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public MessageRole getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public int getSequenceNumber() {
        return sequenceNumber;
    }
}
