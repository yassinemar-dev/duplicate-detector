package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A qualifying canonical duplicate pair found by detection")
public record DuplicateDetectionPair(
        @Schema(description = "Canonical smaller customer id", example = "6") long customerAId,
        @Schema(description = "Canonical larger customer id", example = "924") long customerBId,
        @Schema(description = "Hybrid similarity score", example = "0.8552") double similarity) {
}
