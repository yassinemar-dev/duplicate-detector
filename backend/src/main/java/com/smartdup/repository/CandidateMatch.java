package com.smartdup.repository;

/**
 * Internal repository projection for one nearest-neighbour candidate.
 *
 * <p>Kept out of the API layer so the SQL result can be tested independently
 * from response mapping.</p>
 */
public record CandidateMatch(
        long customerId,
        double similarity,
        double cosineDistance,
        String embeddingModel) {
}
