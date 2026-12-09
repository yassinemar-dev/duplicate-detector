package com.smartdup.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configurable weights and confidence bands for hybrid duplicate scoring.
 *
 * <p>The defaults in {@code application.yml} are initial engineering values.
 * They have not been calibrated against the labelled duplicate set yet.</p>
 *
 * <p>Validation happens during binding, so an invalid configuration fails
 * application startup instead of silently producing misleading scores.</p>
 */
@ConfigurationProperties(prefix = "app.duplicate.scoring")
public record DuplicateScoringProperties(
        double embeddingWeight,
        double nameWeight,
        double emailWeight,
        double phoneWeight,
        double addressWeight,
        double highThreshold,
        double mediumThreshold) {

    private static final double WEIGHT_SUM_TOLERANCE = 1e-6;

    public DuplicateScoringProperties {
        validateWeight("embeddingWeight", embeddingWeight);
        validateWeight("nameWeight", nameWeight);
        validateWeight("emailWeight", emailWeight);
        validateWeight("phoneWeight", phoneWeight);
        validateWeight("addressWeight", addressWeight);

        double sum = embeddingWeight + nameWeight + emailWeight + phoneWeight + addressWeight;
        if (Math.abs(sum - 1.0) > WEIGHT_SUM_TOLERANCE) {
            throw new IllegalArgumentException(
                    "app.duplicate.scoring weights must sum to 1.0 but sum to " + sum);
        }

        validateThreshold("highThreshold", highThreshold);
        validateThreshold("mediumThreshold", mediumThreshold);
        if (mediumThreshold > highThreshold) {
            throw new IllegalArgumentException(
                    "mediumThreshold must be less than or equal to highThreshold");
        }
    }

    private static void validateWeight(String name, double value) {
        if (!Double.isFinite(value) || value < 0.0) {
            throw new IllegalArgumentException(
                    "app.duplicate.scoring." + name + " must be a finite, non-negative number");
        }
    }

    private static void validateThreshold(String name, double value) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(
                    "app.duplicate.scoring." + name + " must be between 0.0 and 1.0");
        }
    }
}
