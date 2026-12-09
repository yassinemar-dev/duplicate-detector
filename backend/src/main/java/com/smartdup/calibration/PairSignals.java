package com.smartdup.calibration;

/**
 * Normalized signals for one calibration pair. Values are already in
 * {@code [0, 1]} and are independent of any weight configuration.
 */
public record PairSignals(long leftId,
                          long rightId,
                          boolean positive,
                          double embeddingSimilarity,
                          double nameSimilarity,
                          double emailSimilarity,
                          double phoneSimilarity,
                          double addressSimilarity) {

    public PairSignals {
        if (leftId == rightId) {
            throw new IllegalArgumentException("self-pairs are not allowed");
        }
        validate("embeddingSimilarity", embeddingSimilarity);
        validate("nameSimilarity", nameSimilarity);
        validate("emailSimilarity", emailSimilarity);
        validate("phoneSimilarity", phoneSimilarity);
        validate("addressSimilarity", addressSimilarity);
    }

    private static void validate(String field, double value) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(field + " must be in [0, 1]");
        }
    }
}
