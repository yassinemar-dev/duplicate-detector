package com.smartdup.exception;

/**
 * Thrown when the Ollama endpoint cannot be reached, times out, or returns an
 * HTTP error. Mapped to HTTP 503 so callers can retry later.
 */
public class EmbeddingUnavailableException extends RuntimeException {

    public EmbeddingUnavailableException(String message) {
        super(message);
    }

    public EmbeddingUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
