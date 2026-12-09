package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Compact customer representation used inside duplicate pairs")
public record CustomerSummary(
        @Schema(example = "1") Long id,
        @Schema(example = "Alexandrie Renault") String fullName,
        @Schema(example = "alexandrie.renault@example.fr", nullable = true) String email,
        @Schema(example = "+33612345678", nullable = true) String phone,
        @Schema(example = "Paris", nullable = true) String city,
        @Schema(example = "false") boolean seedDuplicate,
        @Schema(example = "42", nullable = true) Long originalId) {
}
