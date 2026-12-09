package com.smartdup.calibration;

import com.smartdup.config.DuplicateScoringProperties;

import java.util.List;

/**
 * Shared weight configurations for Phase 5.3 proxy calibration and Phase 6.2
 * real-embedding evaluation. Configuration A is always the current production
 * configuration, so evaluator tie-breaking keeps the historical behaviour.
 */
public final class CalibrationWeightConfigurations {

    private CalibrationWeightConfigurations() {
    }

    public static List<WeightConfiguration> from(DuplicateScoringProperties productionProperties) {
        return List.of(
                new WeightConfiguration("A - Current",
                        new CalibrationWeights(
                                productionProperties.embeddingWeight(),
                                productionProperties.nameWeight(),
                                productionProperties.emailWeight(),
                                productionProperties.phoneWeight(),
                                productionProperties.addressWeight())),
                new WeightConfiguration("B - Embedding-heavy",
                        new CalibrationWeights(0.70, 0.10, 0.05, 0.10, 0.05)),
                new WeightConfiguration("C - Field-balanced",
                        new CalibrationWeights(0.50, 0.20, 0.10, 0.15, 0.05)),
                new WeightConfiguration("D - Identity-heavy",
                        new CalibrationWeights(0.40, 0.20, 0.15, 0.20, 0.05)));
    }
}
