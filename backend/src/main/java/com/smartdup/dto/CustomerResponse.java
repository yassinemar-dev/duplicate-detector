package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Customer record")
public record CustomerResponse(
        @Schema(description = "Customer identifier", example = "1") Long id,
        @Schema(description = "Full name", example = "Alexandrie Renault") String fullName,
        @Schema(description = "Email address", example = "alexandrie.renault@example.fr", nullable = true) String email,
        @Schema(description = "Phone number", example = "+33612345678", nullable = true) String phone,
        @Schema(description = "Street address", example = "12 rue de la Paix", nullable = true) String address,
        @Schema(description = "City", example = "Paris", nullable = true) String city,
        @Schema(description = "Ground-truth flag from the synthetic dataset", example = "false") boolean seedDuplicate,
        @Schema(description = "Source customer for a seed duplicate", example = "42", nullable = true) Long originalId,
        @Schema(description = "Creation timestamp (UTC)", example = "2026-11-03T14:00:00Z") OffsetDateTime createdAt,
        @Schema(description = "Last update timestamp (UTC)", example = "2026-11-03T14:00:00Z") OffsetDateTime updatedAt) {
}
