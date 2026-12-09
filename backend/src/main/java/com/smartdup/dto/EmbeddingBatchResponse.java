package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Result of a batch embedding run")
public record EmbeddingBatchResponse(
        @Schema(description = "Batch size used to page through customers", example = "25") int batchSize,
        @Schema(description = "Total customers in the database", example = "950") long totalCustomers,
        @Schema(description = "Customers selected for this run", example = "950") long selectedCustomers,
        @Schema(description = "Customers attempted", example = "950") long processedCustomers,
        @Schema(description = "New vectors generated", example = "900") long generated,
        @Schema(description = "Customers skipped because content was unchanged", example = "45") long skipped,
        @Schema(description = "Customers whose previous vector was re-activated", example = "0") long reused,
        @Schema(description = "Customers that failed and were not written", example = "5") long failed,
        @Schema(description = "Elapsed wall-clock time in milliseconds", example = "12345") long durationMs,
        @Schema(description = "Per-customer failures; empty when every customer succeeded")
        List<EmbeddingFailureResponse> failures) {
}
