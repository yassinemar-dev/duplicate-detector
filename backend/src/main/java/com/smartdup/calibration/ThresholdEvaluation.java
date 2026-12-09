package com.smartdup.calibration;

/**
 * Metrics at one hybrid-score threshold.
 */
public record ThresholdEvaluation(double threshold, ClassificationMetrics metrics) {

    public ThresholdEvaluation {
        if (!Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException("threshold must be in [0, 1]");
        }
        if (metrics == null) {
            throw new IllegalArgumentException("metrics must not be null");
        }
    }
}
