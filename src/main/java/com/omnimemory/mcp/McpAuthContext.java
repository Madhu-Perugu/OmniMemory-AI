package com.omnimemory.mcp;

import com.omnimemory.auth.UserPrincipal;
import com.omnimemory.common.exception.UnauthorizedException;

/**
 * Thread-scoped holder propagating the authenticated {@link UserPrincipal} from
 * {@link com.omnimemory.auth.ApiKeyAuthFilter} into MCP tool invocations.
 */
public final class McpAuthContext {

    private static final ThreadLocal<UserPrincipal> CURRENT = new ThreadLocal<>();

    private McpAuthContext() {
    }

    public static void set(UserPrincipal principal) {
        CURRENT.set(principal);
    }

    public static void clear() {
        CURRENT.remove();
    }

    public static UserPrincipal requirePrincipal() {
        UserPrincipal principal = CURRENT.get();
        if (principal == null) {
            throw new UnauthorizedException("Authentication required");
        }
        return principal;
    }

    public static String requireUserId() {
        return requirePrincipal().userId();
    }
}
