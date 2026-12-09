package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class CalibrationEvaluatorTest {

    private static final List<WeightConfiguration> CONFIGURATIONS = List.of(
            new WeightConfiguration("A - Current",
                    new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05)),
            new WeightConfiguration("B - Embedding-heavy",
                    new CalibrationWeights(0.70, 0.10, 0.05, 0.10, 0.05)),
            new WeightConfiguration("C - Field-balanced",
                    new CalibrationWeights(0.50, 0.20, 0.10, 0.15, 0.05)),
            new WeightConfiguration("D - Identity-heavy",
                    new CalibrationWeights(0.40, 0.20, 0.15, 0.20, 0.05)));

    private final CalibrationEvaluator evaluator = new CalibrationEvaluator();

    @Test
    void evaluatesEveryRequestedThresholdForTheCurrentConfiguration() {
        CalibrationReport report = evaluate();

        assertThat(report.currentWeightEvaluation().thresholds())
                .extracting(ThresholdEvaluation::threshold)
                .containsExactly(0.50, 0.55, 0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90, 0.95);
        assertThat(report.currentWeightEvaluation().configuration().weights())
                .isEqualTo(new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05));
    }

    @Test
    void identifiesBestF1PrecisionAndRecallPoints() {
        CalibrationReport report = evaluate();

        // Positives score 1.00, 0.91 and 0.33; negatives 0.675, 0.485 and 0.
        assertThat(report.bestF1().threshold()).isEqualTo(0.90);
        assertThat(report.bestF1().metrics().f1()).isCloseTo(0.8, within(1e-12));
        assertThat(report.bestF1().metrics().truePositives()).isEqualTo(2);
        assertThat(report.bestF1().metrics().falsePositives()).isZero();

        assertThat(report.bestPrecision().metrics().precision()).isEqualTo(1.0);
        // Recall is 2/3 for every threshold from 0.50 to 0.90; the documented
        // tie-break prefers higher precision, then the highest threshold.
        assertThat(report.bestRecall().threshold()).isEqualTo(0.90);
        assertThat(report.bestRecall().metrics().recall()).isCloseTo(2.0 / 3.0, within(1e-12));
    }

    @Test
    void calculatesMetricsAtReviewThreshold() {
        CalibrationReport report = evaluate();
        ClassificationMetrics metrics = report.currentWeightEvaluation().atReviewThreshold().metrics();

        assertThat(metrics.truePositives()).isEqualTo(2);
        assertThat(metrics.falsePositives()).isZero();
        assertThat(metrics.trueNegatives()).isEqualTo(3);
        assertThat(metrics.falseNegatives()).isEqualTo(1);
        assertThat(metrics.precision()).isEqualTo(1.0);
        assertThat(metrics.recall()).isCloseTo(2.0 / 3.0, within(1e-12));
        assertThat(metrics.specificity()).isEqualTo(1.0);
    }

    @Test
    void evaluatesAllWeightConfigurations() {
        CalibrationReport report = evaluate();

        assertThat(report.weightEvaluations()).hasSize(4);
        assertThat(report.weightEvaluations()).extracting(evaluation -> evaluation.configuration().label())
                .containsExactly("A - Current", "B - Embedding-heavy",
                        "C - Field-balanced", "D - Identity-heavy");
        assertThat(report.weightEvaluations()).allSatisfy(evaluation -> {
            assertThat(evaluation.thresholds()).hasSize(10);
            assertThat(evaluation.bestF1()).isNotNull();
            assertThat(evaluation.atReviewThreshold()).isNotNull();
        });
        assertThat(report.bestWeightEvaluation()).isNotNull();
        assertThat(report.bestWeightEvaluation().configuration().label()).isNotBlank();
    }

    @Test
    void reportsScoreDistributionsAndOverlap() {
        CalibrationReport report = evaluate();

        assertThat(report.positiveHybridDistribution().count()).isEqualTo(3);
        assertThat(report.positiveHybridDistribution().min()).isCloseTo(0.33, within(1e-12));
        assertThat(report.positiveHybridDistribution().max()).isCloseTo(1.0, within(1e-12));
        assertThat(report.positiveHybridDistribution().mean())
                .isCloseTo((1.0 + 0.91 + 0.33) / 3.0, within(1e-12));

        assertThat(report.negativeHybridDistribution().count()).isEqualTo(3);
        assertThat(report.negativeHybridDistribution().min()).isZero();
        assertThat(report.negativeHybridDistribution().max()).isCloseTo(0.675, within(1e-12));
        assertThat(report.negativeHybridDistribution().mean())
                .isCloseTo((0.675 + 0.485 + 0.0) / 3.0, within(1e-12));

        assertThat(report.overlapRegion()).isEqualTo("[0.3300, 0.6750]");
    }

    @Test
    void reportsFieldDistributionsIncludingHybridScore() {
        CalibrationReport report = evaluate();

        assertThat(report.fieldDistributions())
                .extracting(FieldDistributions::field)
                .containsExactly("embeddingSimilarity", "nameSimilarity", "emailSimilarity",
                        "phoneSimilarity", "addressSimilarity", "hybridScore");
        assertThat(report.fieldDistributions()).allSatisfy(field -> {
            assertThat(field.positive().count()).isEqualTo(3);
            assertThat(field.negative().count()).isEqualTo(3);
        });
    }

    @Test
    void evaluationIsReproducibleForTheSameSignals() {
        CalibrationReport first = evaluate();
        CalibrationReport second = evaluate();

        assertThat(second.bestF1().threshold()).isEqualTo(first.bestF1().threshold());
        assertThat(second.bestF1().metrics()).isEqualTo(first.bestF1().metrics());
        assertThat(second.bestWeightEvaluation().configuration().label())
                .isEqualTo(first.bestWeightEvaluation().configuration().label());
        assertThat(second.positiveHybridDistribution()).isEqualTo(first.positiveHybridDistribution());
        assertThat(second.negativeHybridDistribution()).isEqualTo(first.negativeHybridDistribution());
        assertThat(second.overlapRegion()).isEqualTo(first.overlapRegion());
    }

    @Test
    void rejectsSignalSetsWithoutBothClasses() {
        assertThatThrownBy(() -> evaluator.evaluate(
                List.of(signals(1, 2, true, 1.0, 1.0, 1.0, 1.0, 1.0)),
                CONFIGURATIONS, 2, 1, 42L, "CALIBRATION_PROXY", 0.70))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("positive and one negative");
    }

    private CalibrationReport evaluate() {
        return evaluator.evaluate(signals(), CONFIGURATIONS, 6, 3, 42L, "CALIBRATION_PROXY", 0.70);
    }

    private static List<PairSignals> signals() {
        return List.of(
                signals(1, 2, true, 1.0, 1.0, 1.0, 1.0, 1.0),
                signals(3, 4, true, 0.9, 0.8, 1.0, 1.0, 1.0),
                signals(5, 6, true, 0.5, 0.2, 0.0, 0.0, 0.0),
                signals(7, 8, false, 0.5, 0.9, 1.0, 1.0, 0.8),
                signals(9, 10, false, 0.6, 0.5, 0.0, 0.5, 0.0),
                signals(11, 12, false, 0.0, 0.0, 0.0, 0.0, 0.0));
    }

    private static PairSignals signals(long left,
                                       long right,
                                       boolean positive,
                                       double embedding,
                                       double name,
                                       double email,
                                       double phone,
                                       double address) {
        return new PairSignals(left, right, positive,
                embedding, name, email, phone, address);
    }
}
