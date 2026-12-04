package com.omnimemory.common.exception;

/**
 * Thrown when a create or update operation violates uniqueness or state constraints.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
