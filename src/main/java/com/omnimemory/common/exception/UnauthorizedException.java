package com.omnimemory.common.exception;

/**
 * Thrown when authentication credentials are missing or invalid.
 */
public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException(String message) {
        super(message);
    }
}
