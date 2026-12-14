package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Result of a controlled duplicate detection run")
public record DuplicateDetectionResponse(
        @Schema(description = "Execution mode", example = "DRY_RUN") String mode,
        @Schema(description = "Number of source customers scanned") int sourcesScanned,
        @Schema(description = "Number of candidate rows evaluated by the scorer") int candidatesEvaluated,
        @Schema(description = "Number of qualifying canonical pairs at or above the decision threshold") int qualifying,
        @Schema(description = "Pairs inserted as PENDING (PERSIST mode only)") int inserted,
        @Schema(description = "Qualifying pairs that already existed and were left untouched") int alreadyExisting,
        @Schema(description = "Sources skipped because no active embedding exists") int skippedNoEmbedding,
        @Schema(description = "Decision threshold used", example = "0.76") double thresholdUsed,
        @Schema(description = "Small sample of qualifying pairs (dry-run visibility)") List<DuplicateDetectionPair> sample) {
}
