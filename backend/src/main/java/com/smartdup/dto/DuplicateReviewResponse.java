package com.smartdup.dto;

import com.smartdup.entity.ReviewDecision;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "One append-only review history entry")
public record DuplicateReviewResponse(
        @Schema(description = "Review identifier", example = "1") Long id,
        @Schema(description = "Reviewed duplicate pair", example = "1") Long duplicatePairId,
        @Schema(description = "Reviewer identifier", example = "alice@example.fr") String reviewer,
        @Schema(description = "Review decision", example = "CONFIRMED") ReviewDecision decision,
        @Schema(description = "Optional free-text comment", nullable = true) String comment,
        @Schema(description = "Creation timestamp (UTC)", example = "2026-11-04T16:00:00Z") OffsetDateTime createdAt) {
}
