package com.smartdup.dto;

import com.smartdup.entity.DuplicateStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Detailed duplicate pair with both sides resolved")
public record DuplicatePairDetailResponse(
        @Schema(description = "Pair identifier", example = "1") Long id,
        @Schema(description = "Pair subject type", example = "CUSTOMER", allowableValues = {"CUSTOMER", "PRODUCT"}) String type,
        @Schema(description = "First customer (customer pairs only)", nullable = true) CustomerResponse customerA,
        @Schema(description = "Second customer (customer pairs only)", nullable = true) CustomerResponse customerB,
        @Schema(description = "First product (product pairs only)", nullable = true) ProductResponse productA,
        @Schema(description = "Second product (product pairs only)", nullable = true) ProductResponse productB,
        @Schema(description = "Similarity score in [0, 1]", example = "0.93") double similarity,
        @Schema(description = "Current review status", example = "PENDING") DuplicateStatus status,
        @Schema(description = "Creation timestamp (UTC)", example = "2026-11-03T14:00:00Z") OffsetDateTime createdAt,
        @Schema(description = "Last status update timestamp (UTC)", example = "2026-11-03T14:00:00Z") OffsetDateTime updatedAt) {
}
