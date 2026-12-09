package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Scored customer candidates for one source customer")
public record CandidateSearchResponse(
        @Schema(description = "Customer whose embedding was used as the query vector", example = "1")
        long sourceCustomerId,
        @Schema(description = "Embedding model", example = "nomic-embed-text") String model,
        @Schema(description = "Candidates ordered from highest to lowest hybrid score")
        List<CandidateCustomerResponse> results,
        @Schema(description = "Number of returned candidates", example = "0") int totalCandidates) {
}
