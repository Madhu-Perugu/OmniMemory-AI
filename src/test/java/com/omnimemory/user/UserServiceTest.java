package com.omnimemory.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.omnimemory.auth.ApiKeyHasher;
import com.omnimemory.auth.ApiKeyRepository;
import com.omnimemory.common.exception.ConflictException;
import com.omnimemory.common.exception.ResourceNotFoundException;
import com.omnimemory.user.dto.RegisterUserRequest;
import com.omnimemory.user.dto.RegisterUserResponse;
import com.omnimemory.user.dto.UserProfileResponse;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApiKeyRepository apiKeyRepository;

    @Mock
    private ApiKeyHasher apiKeyHasher;

    @InjectMocks
    private UserService userService;

    @Test
    void registersUserWithHashedApiKey() {
        when(userRepository.findByUsername("alice")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.empty());
        when(apiKeyHasher.generateRawKey()).thenReturn("omni_raw_key");
        when(apiKeyHasher.hash("omni_raw_key")).thenReturn("hashed_key");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        RegisterUserResponse response = userService.register(
                new RegisterUserRequest(" alice ", "ALICE@example.com "));

        assertThat(response.username()).isEqualTo("alice");
        assertThat(response.email()).isEqualTo("alice@example.com");
        assertThat(response.apiKey()).isEqualTo("omni_raw_key");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void rejectsDuplicateUsername() {
        when(userRepository.findByUsername("alice"))
                .thenReturn(Optional.of(new User("alice", "a@example.com", "h")));

        assertThatThrownBy(() -> userService.register(new RegisterUserRequest("alice", "b@example.com")))
                .isInstanceOf(ConflictException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void throwsNotFoundForMissingOrInactiveUser() {
        User inactive = new User("bob", "bob@example.com", "h");
        inactive.setActive(false);
        when(userRepository.findById("user-1")).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> userService.getProfile("user-1"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void returnsProfileForActiveUser() {
        User active = new User("alice", "alice@example.com", "h");
        when(userRepository.findById("user-1")).thenReturn(Optional.of(active));

        UserProfileResponse profile = userService.getProfile("user-1");
        assertThat(profile.username()).isEqualTo("alice");
        assertThat(profile.active()).isTrue();
    }
}
