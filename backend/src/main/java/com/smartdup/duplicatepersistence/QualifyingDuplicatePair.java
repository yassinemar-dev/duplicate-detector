package com.smartdup.duplicatepersistence;

import com.smartdup.dto.DuplicateConfidence;

import java.util.Objects;

/**
 * A scored candidate pair that qualified for persistence.
 *
 * <p>{@code pairKey} is the canonical unordered identity used for storage and
 * deduplication. {@code sourceCustomerId} and {@code matchedCustomerId}
 * preserve the direction in which the existing candidate pipeline discovered
 * the relationship; they are reported for explainability.</p>
 */
public record QualifyingDuplicatePair(
        DuplicatePairKey pairKey,
        long sourceCustomerId,
        long matchedCustomerId,
        double embeddingSimilarity,
        double nameSimilarity,
        double emailSimilarity,
        double phoneSimilarity,
        double addressSimilarity,
        double hybridScore,
        DuplicateConfidence confidence) {

    public QualifyingDuplicatePair {
        Objects.requireNonNull(pairKey, "pairKey must not be null");
        Objects.requireNonNull(confidence, "confidence must not be null");
        if (sourceCustomerId == matchedCustomerId) {
            throw new IllegalArgumentException("Self-pairs are not valid duplicate pairs");
        }
        if (!pairKey.contains(sourceCustomerId) || !pairKey.contains(matchedCustomerId)) {
            throw new IllegalArgumentException("Pair key does not match source and matched customer IDs");
        }
        requireUnitScore("embeddingSimilarity", embeddingSimilarity);
        requireUnitScore("nameSimilarity", nameSimilarity);
        requireUnitScore("emailSimilarity", emailSimilarity);
        requireUnitScore("phoneSimilarity", phoneSimilarity);
        requireUnitScore("addressSimilarity", addressSimilarity);
        requireUnitScore("hybridScore", hybridScore);
    }

    private static void requireUnitScore(String name, double value) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(name + " must be finite and between 0.0 and 1.0");
        }
    }
}
