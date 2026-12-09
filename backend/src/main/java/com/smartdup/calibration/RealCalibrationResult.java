package com.smartdup.calibration;

/**
 * Complete Phase 6.2 result: pair-level report plus real-embedding coverage
 * and the confidence bands produced by the current production thresholds.
 */
public record RealCalibrationResult(CalibrationReport report,
                                    ConfidenceCounts positiveConfidence,
                                    ConfidenceCounts negativeConfidence,
                                    double highThreshold,
                                    double mediumThreshold,
                                    EmbeddingCoverage coverage) {

    public RealCalibrationResult {
        if (report == null || positiveConfidence == null
                || negativeConfidence == null || coverage == null) {
            throw new IllegalArgumentException("result fields must not be null");
        }
    }
}
