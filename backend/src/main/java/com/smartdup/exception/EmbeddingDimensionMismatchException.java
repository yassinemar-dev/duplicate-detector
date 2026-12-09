package com.smartdup.exception;

/**
 * Thrown when the embedding provider returns a vector that does not match the
 * configured model dimension. Mapped to HTTP 502 because the upstream response
 * is unusable, while leaving the previously active embedding untouched.
 */
public class EmbeddingDimensionMismatchException extends RuntimeException {

    public EmbeddingDimensionMismatchException(String message) {
        super(message);
    }
}
