package com.omnimemory.auth;

import com.omnimemory.auth.dto.ApiKeyCreatedResponse;
import com.omnimemory.auth.dto.ApiKeySummaryResponse;
import com.omnimemory.auth.dto.CreateApiKeyRequest;
import com.omnimemory.common.exception.BadRequestException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.user.User;
import com.omnimemory.user.UserService;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages issuance, listing, rotation, and revocation of user-owned API keys.
 */
@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private final UserService userService;
    private final ApiKeyHasher apiKeyHasher;

    public ApiKeyService(
            ApiKeyRepository apiKeyRepository,
            UserService userService,
            ApiKeyHasher apiKeyHasher) {
        this.apiKeyRepository = apiKeyRepository;
        this.userService = userService;
        this.apiKeyHasher = apiKeyHasher;
    }

    @Transactional
    public ApiKeyCreatedResponse createKey(String userId, CreateApiKeyRequest request) {
        if (request.expiresAt() != null && !request.expiresAt().isAfter(Instant.now())) {
            throw new BadRequestException("expiresAt must be in the future");
        }
        User user = userService.findActiveUser(userId);
        return issueKey(user, request.label().trim(), request.expiresAt());
    }

    @Transactional(readOnly = true)
    public List<ApiKeySummaryResponse> listKeys(String userId) {
        return apiKeyRepository.findAllByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(ApiKeySummaryResponse::from)
                .toList();
    }

    @Transactional
    public ApiKeyCreatedResponse rotateKey(String userId, String keyId) {
        ApiKey existing = findOwnedKey(userId, keyId);
        if (existing.isRevoked()) {
            throw new BadRequestException("Cannot rotate a revoked API key");
        }
        existing.revoke();
        apiKeyRepository.save(existing);
        return issueKey(existing.getUser(), existing.getLabel(), existing.getExpiresAt());
    }

    @Transactional
    public void revokeKey(String userId, String keyId) {
        ApiKey existing = findOwnedKey(userId, keyId);
        if (!existing.isRevoked()) {
            existing.revoke();
            apiKeyRepository.save(existing);
        }
    }

    private ApiKeyCreatedResponse issueKey(User user, String label, Instant expiresAt) {
        String rawKey = apiKeyHasher.generateRawKey();
        String keyHash = apiKeyHasher.hash(rawKey);
        String prefix = rawKey.substring(0, Math.min(rawKey.length(), 12));
        ApiKey saved = apiKeyRepository.save(new ApiKey(user, keyHash, prefix, label, expiresAt));
        return new ApiKeyCreatedResponse(
                saved.getId(),
                saved.getLabel(),
                saved.getKeyPrefix(),
                rawKey,
                saved.getExpiresAt(),
                saved.getCreatedAt());
    }

    private ApiKey findOwnedKey(String userId, String keyId) {
        return apiKeyRepository.findByIdAndUserId(keyId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("API key not found"));
    }
}
