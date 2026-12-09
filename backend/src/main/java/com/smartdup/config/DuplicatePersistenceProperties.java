package com.smartdup.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the controlled Phase 6.4 duplicate decision workflow.
 *
 * <p>This is deliberately separate from the HIGH/MEDIUM confidence bands in
 * {@link DuplicateScoringProperties}. Those bands classify a score; this
 * threshold decides whether a scored pair is eligible for
 * {@code duplicate_pairs} persistence. Keeping them separate avoids silently
 * reinterpreting a confidence band as a persistence rule.</p>
 */
@ConfigurationProperties(prefix = "app.duplicate.persistence")
public record DuplicatePersistenceProperties(
        double decisionThreshold,
        int topK,
        double minSimilarity) {

    private static final int MAX_TOP_K = 50;

    public DuplicatePersistenceProperties {
        if (!Double.isFinite(decisionThreshold) || decisionThreshold < 0.0 || decisionThreshold > 1.0) {
            throw new IllegalArgumentException(
                    "app.duplicate.persistence.decision-threshold must be between 0.0 and 1.0");
        }
        if (topK < 1 || topK > MAX_TOP_K) {
            throw new IllegalArgumentException(
                    "app.duplicate.persistence.top-k must be between 1 and " + MAX_TOP_K);
        }
        if (!Double.isFinite(minSimilarity) || minSimilarity < 0.0 || minSimilarity > 1.0) {
            throw new IllegalArgumentException(
                    "app.duplicate.persistence.min-similarity must be between 0.0 and 1.0");
        }
    }
}
