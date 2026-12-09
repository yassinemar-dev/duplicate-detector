package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Aggregated dashboard counters")
public record DashboardStatsResponse(
        @Schema(description = "Total customer rows", example = "950") long totalCustomers,
        @Schema(description = "Customers flagged as seed duplicates", example = "150") long seedDuplicates,
        @Schema(description = "Customers flagged as originals", example = "800") long originalCustomers,
        @Schema(description = "Total product rows", example = "0") long totalProducts,
        @Schema(description = "Active products", example = "0") long activeProducts,
        @Schema(description = "Stored embeddings (all versions)", example = "0") long totalEmbeddings,
        @Schema(description = "Currently active embeddings", example = "0") long activeEmbeddings,
        @Schema(description = "Total duplicate pairs", example = "0") long totalDuplicatePairs,
        @Schema(description = "Pairs awaiting review", example = "0") long pendingDuplicatePairs,
        @Schema(description = "Confirmed pairs", example = "0") long confirmedDuplicatePairs,
        @Schema(description = "Rejected pairs", example = "0") long rejectedDuplicatePairs,
        @Schema(description = "Skipped pairs", example = "0") long skippedDuplicatePairs,
        @Schema(description = "Append-only review rows", example = "0") long totalReviews,
        @Schema(description = "Mean similarity across all pairs", example = "0.87", nullable = true) Double averageSimilarity) {
}
