package com.omnimemory.memory.dto;

/**
 * Result of deactivating expired memories for the authenticated user.
 */
public record ExpiredCleanupResponse(int deactivatedCount) {
}
