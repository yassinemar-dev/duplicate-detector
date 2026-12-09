package com.smartdup.calibration;

import java.util.List;

/**
 * Complete read-only calibration result.
 *
 * <p>{@code embeddingMode} must state whether the embedding signal came from
 * real production model output or from a calibration proxy.</p>
 */
public record CalibrationReport(int totalCustomers,
                                int labelledDuplicates,
                                int positivePairs,
                                int negativePairs,
                                long seed,
                                String embeddingMode,
                                double reviewThreshold,
                                List<WeightEvaluation> weightEvaluations,
                                WeightEvaluation currentWeightEvaluation,
                                ThresholdEvaluation bestF1,
                                ThresholdEvaluation bestPrecision,
                                ThresholdEvaluation bestRecall,
                                ScoreDistribution positiveHybridDistribution,
                                ScoreDistribution negativeHybridDistribution,
                                String overlapRegion,
                                List<FieldDistributions> fieldDistributions,
                                WeightEvaluation bestWeightEvaluation) {

    public CalibrationReport {
        if (totalCustomers < 0 || labelledDuplicates < 0
                || positivePairs < 0 || negativePairs < 0) {
            throw new IllegalArgumentException("dataset counts must be non-negative");
        }
        if (embeddingMode == null || embeddingMode.isBlank()) {
            throw new IllegalArgumentException("embeddingMode must not be blank");
        }
        if (weightEvaluations == null || weightEvaluations.isEmpty()) {
            throw new IllegalArgumentException("weightEvaluations must not be empty");
        }
        weightEvaluations = List.copyOf(weightEvaluations);
        fieldDistributions = List.copyOf(fieldDistributions);
    }
}
