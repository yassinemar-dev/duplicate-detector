package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Schema(description = "Product record")
public record ProductResponse(
        @Schema(description = "Product identifier", example = "1") Long id,
        @Schema(description = "Stock keeping unit", example = "SKU-0001", nullable = true) String sku,
        @Schema(description = "Product name", example = "Cafetière à piston") String name,
        @Schema(description = "Product description", nullable = true) String description,
        @Schema(description = "Brand", example = "Maison Dupont", nullable = true) String brand,
        @Schema(description = "Category", example = "Kitchen", nullable = true) String category,
        @Schema(description = "Price", example = "49.90", nullable = true) BigDecimal price,
        @Schema(description = "ISO-4217 currency code", example = "EUR") String currency,
        @Schema(description = "Whether the product is active", example = "true") boolean active,
        @Schema(description = "Creation timestamp (UTC)", example = "2026-11-03T14:00:00Z") OffsetDateTime createdAt,
        @Schema(description = "Last update timestamp (UTC)", example = "2026-11-03T14:00:00Z") OffsetDateTime updatedAt) {
}
