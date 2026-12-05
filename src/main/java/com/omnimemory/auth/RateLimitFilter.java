package com.omnimemory.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * In-memory sliding-window rate limiter protecting sensitive registration and key-management endpoints.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000L;
    private static final int MAX_TRACKED_BUCKETS = 10_000;

    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final int maxRequestsPerMinute;
    private final ConcurrentHashMap<String, Deque<Long>> requestWindows = new ConcurrentHashMap<>();

    public RateLimitFilter(
            ObjectMapper objectMapper,
            @Value("${omnimemory.rate-limit.enabled:true}") boolean enabled,
            @Value("${omnimemory.rate-limit.requests-per-minute:60}") int maxRequestsPerMinute) {
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        String path = request.getRequestURI();
        boolean isRegistration = "/api/v1/users".equals(path) && HttpMethod.POST.matches(request.getMethod());
        boolean isKeyManagement = path.startsWith("/api/v1/auth/keys");
        boolean isMcp = path.startsWith("/api/v1/mcp");
        return !(isRegistration || isKeyManagement || isMcp);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String bucketKey = resolveBucketKey(request);
        if (!tryAcquire(bucketKey, System.currentTimeMillis())) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Rate limit exceeded. Please retry later.");
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), problem);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private String resolveBucketKey(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
        return remoteAddr + ":" + request.getRequestURI();
    }

    boolean tryAcquire(String bucketKey, long nowMillis) {
        if (requestWindows.size() > MAX_TRACKED_BUCKETS) {
            long cutoff = nowMillis - WINDOW_MILLIS;
            requestWindows.entrySet().removeIf(entry -> {
                Deque<Long> q = entry.getValue();
                synchronized (q) {
                    while (!q.isEmpty() && q.peekFirst() <= cutoff) {
                        q.pollFirst();
                    }
                    return q.isEmpty();
                }
            });
        }
        Deque<Long> timestamps = requestWindows.computeIfAbsent(bucketKey, k -> new ConcurrentLinkedDeque<>());
        synchronized (timestamps) {
            long cutoff = nowMillis - WINDOW_MILLIS;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequestsPerMinute) {
                return false;
            }
            timestamps.addLast(nowMillis);
            return true;
        }
    }
}
