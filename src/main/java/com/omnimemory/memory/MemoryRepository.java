package com.omnimemory.memory;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemoryRepository extends JpaRepository<Memory, String> {

    Optional<Memory> findByIdAndUserId(String id, String userId);

    List<Memory> findAllByUserIdOrderByImportanceDescUpdatedAtDesc(String userId);

    List<Memory> findAllByUserIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(String userId);

    List<Memory> findAllByUserIdAndScopeAndActiveTrueOrderByImportanceDescUpdatedAtDesc(
            String userId, MemoryScope scope);

    List<Memory> findAllByUserIdAndProjectIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(
            String userId, String projectId);

    List<Memory> findAllByUserIdAndSessionIdAndActiveTrueOrderByImportanceDescUpdatedAtDesc(
            String userId, String sessionId);

    List<Memory> findAllByUserIdAndContentHashAndActiveTrue(String userId, String contentHash);

    List<Memory> findAllByUserIdAndScopeAndTitleIgnoreCaseAndActiveTrue(
            String userId, MemoryScope scope, String title);

    @Query("""
            SELECT m FROM Memory m
            WHERE m.user.id = :userId
              AND m.active = :active
              AND (:active = false OR m.expiresAt IS NULL OR m.expiresAt > :now)
              AND (:scope IS NULL OR m.scope = :scope)
              AND (:projectId IS NULL OR m.project.id = :projectId)
              AND (:sessionId IS NULL OR m.session.id = :sessionId)
            ORDER BY m.importance DESC, m.updatedAt DESC
            """)
    Page<Memory> findPaged(
            @Param("userId") String userId,
            @Param("active") boolean active,
            @Param("now") Instant now,
            @Param("scope") MemoryScope scope,
            @Param("projectId") String projectId,
            @Param("sessionId") String sessionId,
            Pageable pageable);
}
