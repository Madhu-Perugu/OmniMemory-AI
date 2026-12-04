package com.omnimemory.memory;

import com.omnimemory.auth.CurrentUser;
import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.memory.dto.ContextResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for assembling AI-ready context for a user, project, and/or session.
 */
@RestController
@RequestMapping("/api/v1/context")
public class ContextController {

    private final ContextService contextService;

    public ContextController(ContextService contextService) {
        this.contextService = contextService;
    }

    @GetMapping
    public ContextResponse getContext(
            @CurrentUser UserPrincipal principal,
            @RequestParam(required = false) String projectId,
            @RequestParam(required = false) String sessionId,
            @RequestParam(required = false) String query,
            @RequestParam(defaultValue = "20") int memoryLimit,
            @RequestParam(defaultValue = "10") int messageLimit,
            @RequestParam(required = false) Integer maxChars) {
        return contextService.assembleContext(
                principal.userId(), projectId, sessionId, query, memoryLimit, messageLimit, maxChars);
    }
}
