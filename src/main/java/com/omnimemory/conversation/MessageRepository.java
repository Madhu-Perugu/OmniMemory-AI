package com.omnimemory.conversation;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, String> {

    List<Message> findAllByConversationIdOrderBySequenceNumberAsc(String conversationId);

    Page<Message> findAllByConversationIdOrderBySequenceNumberAsc(String conversationId, Pageable pageable);

    Optional<Message> findTopByConversationIdOrderBySequenceNumberDesc(String conversationId);
}
