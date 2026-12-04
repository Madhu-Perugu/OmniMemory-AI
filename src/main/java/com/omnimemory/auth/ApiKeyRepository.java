package com.omnimemory.auth;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApiKeyRepository extends JpaRepository<ApiKey, String> {

    @Query("SELECT k FROM ApiKey k JOIN FETCH k.user u WHERE k.keyHash = :keyHash AND k.revoked = false AND u.active = true")
    Optional<ApiKey> findActiveByKeyHash(@Param("keyHash") String keyHash);

    List<ApiKey> findAllByUserIdOrderByCreatedAtDesc(String userId);

    Optional<ApiKey> findByIdAndUserId(String id, String userId);
}
