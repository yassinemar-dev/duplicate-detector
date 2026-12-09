package com.smartdup.calibration;

import java.util.List;

/**
 * Full evaluation of one weight configuration: the threshold sweep, its best
 * F1 point and the metrics at the reference review threshold.
 */
public record WeightEvaluation(WeightConfiguration configuration,
                               List<ThresholdEvaluation> thresholds,
                               ThresholdEvaluation bestF1,
                               ThresholdEvaluation atReviewThreshold) {

    public WeightEvaluation {
        if (configuration == null || bestF1 == null || atReviewThreshold == null) {
            throw new IllegalArgumentException("weight evaluation fields must not be null");
        }
        thresholds = List.copyOf(thresholds);
    }
}
