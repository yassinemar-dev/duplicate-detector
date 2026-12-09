package com.smartdup.calibration;

/**
 * Positive and negative distributions for one individual signal.
 */
public record FieldDistributions(String field,
                                 ScoreDistribution positive,
                                 ScoreDistribution negative) {

    public FieldDistributions {
        if (field == null || field.isBlank()) {
            throw new IllegalArgumentException("field must not be blank");
        }
        if (positive == null || negative == null) {
            throw new IllegalArgumentException("distributions must not be null");
        }
    }
}
