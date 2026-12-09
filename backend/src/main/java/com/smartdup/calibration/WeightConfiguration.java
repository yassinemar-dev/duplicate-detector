package com.smartdup.calibration;

import java.util.Objects;

/**
 * A named weight configuration evaluated during calibration.
 */
public record WeightConfiguration(String label, CalibrationWeights weights) {

    public WeightConfiguration {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("weight configuration label must not be blank");
        }
        Objects.requireNonNull(weights, "weights must not be null");
    }
}
