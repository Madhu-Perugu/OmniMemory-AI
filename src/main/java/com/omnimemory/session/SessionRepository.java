package com.omnimemory.session;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SessionRepository extends JpaRepository<Session, String> {

    List<Session> findAllByUserIdOrderByStartedAtDesc(String userId);

    List<Session> findAllByUserIdAndProjectIdOrderByStartedAtDesc(String userId, String projectId);

    List<Session> findAllByUserIdAndStatusOrderByStartedAtDesc(String userId, SessionStatus status);

    Optional<Session> findByIdAndUserId(String id, String userId);
}
