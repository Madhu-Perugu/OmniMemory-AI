package com.omnimemory.session;

import com.omnimemory.auth.CurrentUser;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.session.dto.CreateSessionRequest;
import com.omnimemory.session.dto.SessionResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for managing AI working sessions.
 */
@RestController
@RequestMapping("/api/v1/sessions")
public class SessionController {

    private final SessionService sessionService;

    public SessionController(SessionService sessionService) {
        this.sessionService = sessionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SessionResponse create(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody CreateSessionRequest request) {
        return sessionService.create(principal.userId(), request);
    }

    @GetMapping
    public List<SessionResponse> list(
            @CurrentUser UserPrincipal principal,
            @RequestParam(required = false) String projectId,
            @RequestParam(required = false) SessionStatus status) {
        return sessionService.list(principal.userId(), projectId, status);
    }

    @GetMapping("/{sessionId}")
    public SessionResponse get(
            @CurrentUser UserPrincipal principal,
            @PathVariable String sessionId) {
        return sessionService.get(principal.userId(), sessionId);
    }

    @PostMapping("/{sessionId}/close")
    public SessionResponse close(
            @CurrentUser UserPrincipal principal,
            @PathVariable String sessionId) {
        return sessionService.close(principal.userId(), sessionId);
    }
}
