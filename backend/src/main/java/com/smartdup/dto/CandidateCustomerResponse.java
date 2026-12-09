package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "One customer candidate with semantic and deterministic similarity signals")
public record CandidateCustomerResponse(
        @Schema(description = "Candidate customer identifier", example = "802") long customerId,
        @Schema(description = "Embedding model used for the comparison",
                example = "nomic-embed-text") String embeddingModel,
        @Schema(description = "Raw pgvector cosine distance", example = "0.07") double cosineDistance,
        @Schema(description = "Semantic similarity, 1 - cosine distance, clamped to [0, 1]",
                example = "0.93") double embeddingSimilarity,
        @Schema(description = "Normalized fuzzy name similarity", example = "0.96")
        double nameSimilarity,
        @Schema(description = "Exact normalized email similarity", example = "1.0")
        double emailSimilarity,
        @Schema(description = "Exact normalized phone similarity", example = "1.0")
        double phoneSimilarity,
        @Schema(description = "Normalized fuzzy address similarity", example = "0.82")
        double addressSimilarity,
        @Schema(description = "Weighted hybrid duplicate score", example = "0.934")
        double hybridScore,
        @Schema(description = "Confidence band derived from the hybrid score")
        DuplicateConfidence confidence) {
}
