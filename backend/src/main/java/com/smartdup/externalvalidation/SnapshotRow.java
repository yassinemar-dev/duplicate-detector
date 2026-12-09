package com.smartdup.externalvalidation;

/**
 * One canonical candidate pair in the in-memory read-only snapshot.
 *
 * <p>The analysis fields in this record are internal only. They are never
 * written to reviewer-visible artifacts.</p>
 */
public record SnapshotRow(
        String pairId,
        long sourceCustomerId,
        long candidateCustomerId,
        long canonicalFirstId,
        long canonicalSecondId,
        int retrievalRank,
        double cosineDistance,
        double embeddingSimilarity,
        double nameSimilarity,
        double emailSimilarity,
        double phoneSimilarity,
        double addressSimilarity,
        double hybridScore,
        String confidence,
        boolean productionDecision,
        boolean guardrailDecision,
        String modelNameVersion,
        String scoringConfigurationVersion,
        String datasetChecksum,
        CustomerView source,
        CustomerView candidate) {
}
