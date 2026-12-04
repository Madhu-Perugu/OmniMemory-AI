package com.omnimemory.auth;

import com.omnimemory.auth.dto.ApiKeyCreatedResponse;
import com.omnimemory.auth.dto.ApiKeySummaryResponse;
import com.omnimemory.auth.dto.CreateApiKeyRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for managing multiple API keys, rotation, and revocation.
 */
@RestController
@RequestMapping("/api/v1/auth/keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiKeyCreatedResponse createKey(
            @CurrentUser UserPrincipal principal,
            @Valid @RequestBody CreateApiKeyRequest request) {
        return apiKeyService.createKey(principal.userId(), request);
    }

    @GetMapping
    public List<ApiKeySummaryResponse> listKeys(@CurrentUser UserPrincipal principal) {
        return apiKeyService.listKeys(principal.userId());
    }

    @PostMapping("/{keyId}/rotate")
    public ApiKeyCreatedResponse rotateKey(
            @CurrentUser UserPrincipal principal,
            @PathVariable String keyId) {
        return apiKeyService.rotateKey(principal.userId(), keyId);
    }

    @DeleteMapping("/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeKey(
            @CurrentUser UserPrincipal principal,
            @PathVariable String keyId) {
        apiKeyService.revokeKey(principal.userId(), keyId);
    }
}
