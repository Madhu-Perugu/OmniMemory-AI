package com.omnimemory.project;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectRepository extends JpaRepository<Project, String> {

    List<Project> findAllByUserIdOrderByCreatedAtDesc(String userId);

    List<Project> findAllByUserIdAndArchivedOrderByCreatedAtDesc(String userId, boolean archived);

    Optional<Project> findByIdAndUserId(String id, String userId);
}
