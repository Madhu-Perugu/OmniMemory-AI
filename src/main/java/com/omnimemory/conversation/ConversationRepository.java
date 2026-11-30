package com.omnimemory.conversation;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationRepository extends JpaRepository<Conversation, String> {

    List<Conversation> findAllByUserIdOrderByCreatedAtDesc(String userId);

    List<Conversation> findAllByUserIdAndProjectIdOrderByCreatedAtDesc(String userId, String projectId);

    List<Conversation> findAllByUserIdAndSessionIdOrderByCreatedAtDesc(String userId, String sessionId);

    Optional<Conversation> findByIdAndUserId(String id, String userId);
}
