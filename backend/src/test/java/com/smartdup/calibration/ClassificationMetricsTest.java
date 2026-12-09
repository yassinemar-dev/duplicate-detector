package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class ClassificationMetricsTest {

    @Test
    void calculatesMetricsForPerfectClassification() {
        ClassificationMetrics metrics = ClassificationMetrics.from(List.of(
                new ScoredPair(true, 0.90),
                new ScoredPair(true, 0.80),
                new ScoredPair(false, 0.20),
                new ScoredPair(false, 0.10)), 0.50);

        assertThat(metrics.truePositives()).isEqualTo(2);
        assertThat(metrics.falsePositives()).isZero();
        assertThat(metrics.trueNegatives()).isEqualTo(2);
        assertThat(metrics.falseNegatives()).isZero();
        assertThat(metrics.precision()).isEqualTo(1.0);
        assertThat(metrics.recall()).isEqualTo(1.0);
        assertThat(metrics.f1()).isEqualTo(1.0);
        assertThat(metrics.accuracy()).isEqualTo(1.0);
        assertThat(metrics.specificity()).isEqualTo(1.0);
        assertThat(metrics.falsePositiveRate()).isZero();
        assertThat(metrics.falseNegativeRate()).isZero();
    }

    @Test
    void calculatesCurrentPromptExampleMetrics() {
        // 1 positive above threshold, 1 positive below, 1 negative above,
        // 1 negative below.
        ClassificationMetrics metrics = ClassificationMetrics.from(List.of(
                new ScoredPair(true, 0.90),
                new ScoredPair(true, 0.40),
                new ScoredPair(false, 0.80),
                new ScoredPair(false, 0.10)), 0.50);

        assertThat(metrics.truePositives()).isEqualTo(1);
        assertThat(metrics.falsePositives()).isEqualTo(1);
        assertThat(metrics.trueNegatives()).isEqualTo(1);
        assertThat(metrics.falseNegatives()).isEqualTo(1);
        assertThat(metrics.precision()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.recall()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.f1()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.accuracy()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.specificity()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.falsePositiveRate()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.falseNegativeRate()).isCloseTo(0.5, within(1e-12));
    }

    @Test
    void thresholdIsInclusive() {
        ClassificationMetrics metrics = ClassificationMetrics.from(
                List.of(new ScoredPair(true, 0.50), new ScoredPair(false, 0.50)), 0.50);

        assertThat(metrics.truePositives()).isEqualTo(1);
        assertThat(metrics.falsePositives()).isEqualTo(1);
    }

    @Test
    void handlesZeroDenominatorsSafely() {
        ClassificationMetrics noNegatives = ClassificationMetrics.from(
                List.of(new ScoredPair(true, 0.90)), 0.50);
        assertThat(noNegatives.precision()).isEqualTo(1.0);
        assertThat(noNegatives.recall()).isEqualTo(1.0);
        assertThat(noNegatives.f1()).isEqualTo(1.0);
        assertThat(noNegatives.specificity()).isZero();
        assertThat(noNegatives.falsePositiveRate()).isZero();

        ClassificationMetrics noPositives = ClassificationMetrics.from(
                List.of(new ScoredPair(false, 0.10)), 0.50);
        assertThat(noPositives.precision()).isZero();
        assertThat(noPositives.recall()).isZero();
        assertThat(noPositives.f1()).isZero();
        assertThat(noPositives.specificity()).isEqualTo(1.0);
        assertThat(noPositives.falseNegativeRate()).isZero();

        ClassificationMetrics empty = ClassificationMetrics.from(List.of(), 0.50);
        assertThat(empty.total()).isZero();
        assertThat(empty.precision()).isZero();
        assertThat(empty.recall()).isZero();
        assertThat(empty.f1()).isZero();
        assertThat(empty.accuracy()).isZero();
        assertThat(empty.specificity()).isZero();
        assertThat(empty.falsePositiveRate()).isZero();
        assertThat(empty.falseNegativeRate()).isZero();
    }
}
