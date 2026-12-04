package com.omnimemory.memory;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
