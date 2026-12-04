package com.omnimemory.user;

import com.omnimemory.auth.ApiKey;
import com.omnimemory.auth.ApiKeyHasher;
import com.omnimemory.auth.ApiKeyRepository;
import com.omnimemory.common.exception.ConflictException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.user.dto.RegisterUserRequest;
import com.omnimemory.user.dto.RegisterUserResponse;
import com.omnimemory.user.dto.UserProfileResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manages user registration, API key issuance, and profile retrieval.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyHasher apiKeyHasher;

    public UserService(
            UserRepository userRepository,
            ApiKeyRepository apiKeyRepository,
            ApiKeyHasher apiKeyHasher) {
        this.userRepository = userRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyHasher = apiKeyHasher;
    }

    @Transactional
    public RegisterUserResponse register(RegisterUserRequest request) {
        String normalizedUsername = request.username().trim();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.findByUsername(normalizedUsername).isPresent()) {
            throw new ConflictException("Username is already taken");
        }
        if (userRepository.findByEmail(normalizedEmail).isPresent()) {
            throw new ConflictException("Email is already registered");
        }

        String rawKey = apiKeyHasher.generateRawKey();
        String keyHash = apiKeyHasher.hash(rawKey);
        String keyPrefix = rawKey.substring(0, Math.min(rawKey.length(), 12));
        User saved = userRepository.save(new User(normalizedUsername, normalizedEmail, null));
        apiKeyRepository.save(new ApiKey(saved, keyHash, keyPrefix, "default", null));

        return new RegisterUserResponse(
                saved.getId(),
                saved.getUsername(),
                saved.getEmail(),
                rawKey,
                saved.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String userId) {
        User user = findActiveUser(userId);
        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.isActive(),
                user.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public User findActiveUser(String userId) {
        return userRepository.findById(userId)
                .filter(User::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
