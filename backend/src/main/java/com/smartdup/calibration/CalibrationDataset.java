package com.smartdup.calibration;

import java.util.List;

/**
 * Positive and negative calibration pairs generated from the existing seed
 * labels and a deterministic negative sample.
 */
public record CalibrationDataset(List<CalibrationPair> positives,
                                 List<CalibrationPair> negatives,
                                 long seed) {

    public CalibrationDataset {
        positives = List.copyOf(positives);
        negatives = List.copyOf(negatives);
    }

    public List<CalibrationPair> all() {
        return java.util.stream.Stream.concat(positives.stream(), negatives.stream()).toList();
    }

    public int positiveCount() {
        return positives.size();
    }

    public int negativeCount() {
        return negatives.size();
    }
}
