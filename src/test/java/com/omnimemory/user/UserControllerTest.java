package com.omnimemory.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.omnimemory.auth.ApiKeyHasher;
import com.omnimemory.user.dto.RegisterUserResponse;
import com.omnimemory.user.dto.UserProfileResponse;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(UserController.class)
@Import(ApiKeyHasher.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApiKeyHasher apiKeyHasher;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void registersUserWithoutAuthHeader() throws Exception {
        when(userService.register(any())).thenReturn(new RegisterUserResponse(
                "u-1", "alice", "alice@example.com", "omni_secret", Instant.now()));

        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"alice","email":"alice@example.com"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("u-1"))
                .andExpect(jsonPath("$.apiKey").value("omni_secret"));
    }

    @Test
    void returnsBadRequestOnInvalidRegistrationPayload() throws Exception {
        mockMvc.perform(post("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"a","email":"not-an-email"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.email").exists());
    }

    @Test
    void rejectsUnauthenticatedProfileRequest() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Missing API key"));
    }

    @Test
    void allowsAuthenticatedProfileRequestWithApiKey() throws Exception {
        String rawKey = "omni_valid_key";
        String hash = apiKeyHasher.hash(rawKey);
        User user = new User("alice", "alice@example.com", hash);
        ReflectionTestUtils.setField(user, "id", "u-1");

        when(userRepository.findByApiKeyHashAndActiveTrue(hash)).thenReturn(Optional.of(user));
        when(userService.getProfile("u-1")).thenReturn(
                new UserProfileResponse("u-1", "alice", "alice@example.com", true, Instant.now()));

        mockMvc.perform(get("/api/v1/users/me").header("X-API-Key", rawKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("u-1"))
                .andExpect(jsonPath("$.username").value("alice"));
    }

    @Test
    void enforcesRegistrationTokenWhenConfigured() {
        UserController guarded = new UserController(userService, "secret-token");
        com.omnimemory.user.dto.RegisterUserRequest req =
                new com.omnimemory.user.dto.RegisterUserRequest("alice", "alice@example.com");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> guarded.register("wrong", req))
                .isInstanceOf(com.omnimemory.common.exception.UnauthorizedException.class);

        when(userService.register(req)).thenReturn(new RegisterUserResponse(
                "u-1", "alice", "alice@example.com", "omni_secret", Instant.now()));
        RegisterUserResponse ok = guarded.register("secret-token", req);
        org.assertj.core.api.Assertions.assertThat(ok.id()).isEqualTo("u-1");
    }
}
