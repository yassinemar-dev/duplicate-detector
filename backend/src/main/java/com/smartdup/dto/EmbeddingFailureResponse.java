package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One customer that failed during batch generation")
public record EmbeddingFailureResponse(
        @Schema(description = "Customer identifier", example = "42") Long customerId,
        @Schema(description = "Failure reason", example = "Ollama embedding service is unavailable") String message) {
}
