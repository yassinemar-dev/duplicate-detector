package com.smartdup.duplicatepersistence;

import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.config.DuplicateScoringProperties;

import java.util.List;
import java.util.Objects;

/** Immutable result of the full read-only candidate/decision pass. */
public record DuplicateDecisionResult(
        Config config,
        int evaluatedCustomers,
        List<QualifyingDuplicatePair> qualifyingPairs) {

    public DuplicateDecisionResult {
        Objects.requireNonNull(config, "config must not be null");
        qualifyingPairs = List.copyOf(qualifyingPairs);
    }

    public record Config(
            String model,
            double embeddingWeight,
            double nameWeight,
            double emailWeight,
            double phoneWeight,
            double addressWeight,
            double highThreshold,
            double mediumThreshold,
            double decisionThreshold,
            int topK,
            double minSimilarity) {

        public static Config from(String model,
                                  DuplicateScoringProperties scoring,
                                  DuplicatePersistenceProperties persistence) {
            return new Config(
                    model,
                    scoring.embeddingWeight(),
                    scoring.nameWeight(),
                    scoring.emailWeight(),
                    scoring.phoneWeight(),
                    scoring.addressWeight(),
                    scoring.highThreshold(),
                    scoring.mediumThreshold(),
                    persistence.decisionThreshold(),
                    persistence.topK(),
                    persistence.minSimilarity());
        }
    }
}
