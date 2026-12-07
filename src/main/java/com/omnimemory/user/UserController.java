package com.omnimemory.user;

import com.omnimemory.auth.CurrentUser;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.common.exception.UnauthorizedException;
import com.omnimemory.user.dto.RegisterUserRequest;
import com.omnimemory.user.dto.RegisterUserResponse;
import com.omnimemory.user.dto.UserProfileResponse;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for user registration and authenticated profile lookup.
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;
    private final String registrationToken;

    public UserController(UserService userService) {
        this(userService, "");
    }

    @Autowired
    public UserController(
            UserService userService,
            @Value("${omnimemory.auth.registration-token:}") String registrationToken) {
        this.userService = userService;
        this.registrationToken = registrationToken != null ? registrationToken.trim() : "";
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterUserResponse register(
            @RequestHeader(value = "X-Registration-Token", required = false) String providedToken,
            @Valid @RequestBody RegisterUserRequest request) {
        if (!registrationToken.isEmpty()) {
            byte[] expected = registrationToken.getBytes(StandardCharsets.UTF_8);
            byte[] actual = (providedToken != null ? providedToken.trim() : "").getBytes(StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(expected, actual)) {
                throw new UnauthorizedException("Invalid or missing registration token");
            }
        }
        return userService.register(request);
    }

    @GetMapping("/me")
    public UserProfileResponse getCurrentUser(@CurrentUser UserPrincipal principal) {
        return userService.getProfile(principal.userId());
    }
}
