package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class CalibrationWeightsTest {

    @Test
    void computesWeightedHybridScore() {
        CalibrationWeights weights = new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05);
        PairSignals signals = new PairSignals(1, 2, true, 0.8, 0.6, 1.0, 0.5, 0.25);

        assertThat(weights.hybrid(signals))
                .isCloseTo(0.60 * 0.8 + 0.15 * 0.6 + 0.10 * 1.0
                        + 0.10 * 0.5 + 0.05 * 0.25, within(1e-12));
    }

    @Test
    void clampsHybridScoreToOne() {
        CalibrationWeights weights = new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05);
        PairSignals signals = new PairSignals(1, 2, true, 1.0, 1.0, 1.0, 1.0, 1.0);

        assertThat(weights.hybrid(signals)).isEqualTo(1.0);
    }

    @Test
    void rejectsWeightsThatDoNotSumToOne() {
        assertThatThrownBy(() -> new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sum to 1.0");
    }

    @Test
    void rejectsNegativeOrNonFiniteWeights() {
        assertThatThrownBy(() -> new CalibrationWeights(-0.10, 0.55, 0.20, 0.25, 0.10))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non-negative");
        assertThatThrownBy(() -> new CalibrationWeights(Double.NaN, 0.55, 0.20, 0.25, 0.0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
