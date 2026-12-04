package com.omnimemory.common.exception;

/**
 * Thrown when a request is structurally valid but violates domain rules.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
