package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Aggregate embedding pipeline counters")
public record EmbeddingStatsResponse(
        @Schema(description = "Active embedding model", example = "nomic-embed-text") String model,
        @Schema(description = "Expected vector dimension", example = "768") int dimensions,
        @Schema(description = "Total customer rows", example = "950") long totalCustomers,
        @Schema(description = "Customers with an active vector for the current model", example = "1")
        long customersWithActiveEmbedding,
        @Schema(description = "Customers still waiting for an embedding", example = "949")
        long customersWithoutActiveEmbedding,
        @Schema(description = "All stored embedding rows, including superseded versions", example = "1")
        long totalEmbeddings,
        @Schema(description = "Rows currently marked active across all models", example = "1")
        long activeEmbeddings,
        @Schema(description = "Superseded/inactive rows preserved for audit", example = "0")
        long inactiveEmbeddings) {
}
