package com.omnimemory.auth;

/**
 * Immutable representation of the authenticated user attached to a request.
 */
public record UserPrincipal(String userId, String username) {
}
