package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Outcome of one customer embedding generation")
public enum EmbeddingGenerationStatus {

    @Schema(description = "A new vector was generated and stored")
    GENERATED,

    @Schema(description = "The active vector already matches the current customer content")
    SKIPPED,

    @Schema(description = "A previously stored vector for the same content was re-activated")
    REUSED
}
