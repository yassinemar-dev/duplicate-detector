package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(description = "Compact product representation used inside duplicate pairs")
public record ProductSummary(
        @Schema(example = "1") Long id,
        @Schema(example = "SKU-0001", nullable = true) String sku,
        @Schema(example = "Cafetière à piston") String name,
        @Schema(example = "Maison Dupont", nullable = true) String brand,
        @Schema(example = "Kitchen", nullable = true) String category,
        @Schema(example = "49.90", nullable = true) BigDecimal price,
        @Schema(example = "EUR") String currency,
        @Schema(example = "true") boolean active) {
}
