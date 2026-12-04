package com.omnimemory.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.omnimemory.mcp.McpAuthContext;
import com.omnimemory.user.User;
import com.omnimemory.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Authenticates {@code /api/v1/**} requests using {@code X-API-Key} or {@code Authorization: Bearer <key>}.
 */
@Component
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String AUTHENTICATED_USER_ATTR = "omnimemory.authenticatedUser";
    public static final String API_KEY_HEADER = "X-API-Key";
    private static final String BEARER_PREFIX = "Bearer ";

    private final ObjectProvider<ApiKeyRepository> apiKeyRepositoryProvider;
    private final ObjectProvider<UserRepository> userRepositoryProvider;
    private final ObjectProvider<ApiKeyHasher> apiKeyHasherProvider;
    private final ObjectMapper objectMapper;

    public ApiKeyAuthFilter(
            ObjectProvider<ApiKeyRepository> apiKeyRepositoryProvider,
            ObjectProvider<UserRepository> userRepositoryProvider,
            ObjectProvider<ApiKeyHasher> apiKeyHasherProvider,
            ObjectMapper objectMapper) {
        this.apiKeyRepositoryProvider = apiKeyRepositoryProvider;
        this.userRepositoryProvider = userRepositoryProvider;
        this.apiKeyHasherProvider = apiKeyHasherProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!path.startsWith("/api/v1/")) {
            return true;
        }
        if ("/api/v1/health".equals(path) && HttpMethod.GET.matches(request.getMethod())) {
            return true;
        }
        return "/api/v1/users".equals(path) && HttpMethod.POST.matches(request.getMethod());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        Optional<String> rawKey = extractApiKey(request);
        if (rawKey.isEmpty()) {
            writeUnauthorized(response, "Missing API key");
            return;
        }

        ApiKeyRepository apiKeyRepository = apiKeyRepositoryProvider.getIfAvailable();
        UserRepository userRepository = userRepositoryProvider.getIfAvailable();
        ApiKeyHasher apiKeyHasher = apiKeyHasherProvider.getIfAvailable();
        if (apiKeyHasher == null || (apiKeyRepository == null && userRepository == null)) {
            writeUnauthorized(response, "Authentication service unavailable");
            return;
        }

        String hash = apiKeyHasher.hash(rawKey.get());
        Instant now = Instant.now();

        if (apiKeyRepository != null) {
            Optional<ApiKey> apiKeyOpt = apiKeyRepository.findActiveByKeyHash(hash);
            if (apiKeyOpt.isPresent()) {
                ApiKey apiKey = apiKeyOpt.get();
                if (apiKey.isExpired(now)) {
                    writeUnauthorized(response, "API key has expired");
                    return;
                }
                apiKey.markUsed(now);
                apiKeyRepository.save(apiKey);
                proceedAs(apiKey.getUser(), request, response, filterChain);
                return;
            }
        }

        Optional<User> legacyUser = userRepository != null
                ? userRepository.findByApiKeyHashAndActiveTrue(hash)
                : Optional.empty();
        if (legacyUser.isEmpty()) {
            writeUnauthorized(response, "Invalid or inactive API key");
            return;
        }

        proceedAs(legacyUser.get(), request, response, filterChain);
    }

    private void proceedAs(
            User authenticated,
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        UserPrincipal principal = new UserPrincipal(authenticated.getId(), authenticated.getUsername());
        request.setAttribute(AUTHENTICATED_USER_ATTR, principal);
        McpAuthContext.set(principal);
        try {
            filterChain.doFilter(request, response);
        } finally {
            McpAuthContext.clear();
        }
    }

    private Optional<String> extractApiKey(HttpServletRequest request) {
        String headerKey = request.getHeader(API_KEY_HEADER);
        if (headerKey != null && !headerKey.isBlank()) {
            return Optional.of(headerKey.trim());
        }
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            String token = authHeader.substring(BEARER_PREFIX.length()).trim();
            if (!token.isEmpty()) {
                return Optional.of(token);
            }
        }
        return Optional.empty();
    }

    private void writeUnauthorized(HttpServletResponse response, String detailMessage) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detailMessage);
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), problem);
    }
}
