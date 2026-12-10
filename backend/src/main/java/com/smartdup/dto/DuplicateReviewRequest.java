package com.smartdup.dto;

import com.smartdup.entity.ReviewDecision;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Human review decision for a duplicate pair")
public record DuplicateReviewRequest(
        @Schema(description = "Review decision", example = "CONFIRMED",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "decision is required")
        ReviewDecision decision,

        @Schema(description = "Reviewer identifier", example = "alice@example.fr",
                requiredMode = Schema.RequiredMode.REQUIRED, maxLength = 120)
        @NotBlank(message = "reviewer is required")
        @Size(max = 120, message = "reviewer must be at most 120 characters")
        String reviewer,

        @Schema(description = "Optional free-text comment", example = "Same person, different email",
                maxLength = 4000)
        @Size(max = 4000, message = "comment must be at most 4000 characters")
        String comment) {
}
