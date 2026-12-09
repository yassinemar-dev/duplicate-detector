package com.smartdup.calibration;

/**
 * One labelled pair with its weighted hybrid score.
 */
public record ScoredPair(boolean positive, double score) {

    public ScoredPair {
        if (!Double.isFinite(score) || score < 0.0 || score > 1.0) {
            throw new IllegalArgumentException("score must be in [0, 1]");
        }
    }
}
