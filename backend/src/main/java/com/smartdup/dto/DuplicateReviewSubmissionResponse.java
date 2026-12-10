package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Result of submitting a duplicate review")
public record DuplicateReviewSubmissionResponse(
        @Schema(description = "Pair after the status update") DuplicatePairDetailResponse pair,
        @Schema(description = "Newly appended review") DuplicateReviewResponse review) {
}
