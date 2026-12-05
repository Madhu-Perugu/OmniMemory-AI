package com.omnimemory.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {

    @Test
    void enforcesRequestsPerMinuteLimitAndReturns429() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), true, 2);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/users");
            req.setRemoteAddr("10.0.0.1");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/v1/users");
        blockedReq.setRemoteAddr("10.0.0.1");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isEqualTo("60");
        assertThat(blockedRes.getContentAsString()).contains("Rate limit exceeded");
    }

    @Test
    void enforcesRateLimitOnMcpEndpoint() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), true, 1);

        MockHttpServletRequest req1 = new MockHttpServletRequest("POST", "/api/v1/mcp");
        req1.setRemoteAddr("10.0.0.2");
        MockHttpServletResponse res1 = new MockHttpServletResponse();
        filter.doFilter(req1, res1, new MockFilterChain());
        assertThat(res1.getStatus()).isEqualTo(200);

        MockHttpServletRequest req2 = new MockHttpServletRequest("POST", "/api/v1/mcp");
        req2.setRemoteAddr("10.0.0.2");
        MockHttpServletResponse res2 = new MockHttpServletResponse();
        filter.doFilter(req2, res2, new MockFilterChain());
        assertThat(res2.getStatus()).isEqualTo(429);
        assertThat(res2.getHeader("Retry-After")).isEqualTo("60");
    }

    @Test
    void doesNotFilterNonSensitiveEndpoints() {
        RateLimitFilter filter = new RateLimitFilter(new ObjectMapper(), true, 1);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/health");
        assertThat(filter.shouldNotFilter(req)).isTrue();
    }
}
