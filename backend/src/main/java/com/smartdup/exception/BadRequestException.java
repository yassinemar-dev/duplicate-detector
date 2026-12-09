package com.smartdup.exception;

/**
 * Thrown for invalid client input that is not already covered by Bean
 * Validation. Mapped to HTTP 400.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
