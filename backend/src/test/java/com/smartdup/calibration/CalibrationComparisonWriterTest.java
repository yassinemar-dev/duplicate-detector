package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CalibrationComparisonWriterTest {

    private final CalibrationEvaluator evaluator = new CalibrationEvaluator();
    private final CalibrationComparisonWriter writer = new CalibrationComparisonWriter();

    @Test
    void rendersProxyVersusRealComparisonFromIdenticalMethodology() {
        CalibrationReport proxy = evaluator.evaluate(
                signals(0.9, 0.1), configurations(), 4, 2, 42L,
                CalibrationService.EMBEDDING_MODE, 0.70);
        CalibrationReport real = evaluator.evaluate(
                signals(0.7, 0.3), configurations(), 4, 2, 42L,
                "REAL_PRODUCTION_EMBEDDINGS (nomic-embed-text, 768 dims)", 0.70);

        String markdown = writer.toMarkdown(proxy, real);

        assertThat(markdown).contains("Phase 6.2 vs Phase 5.3");
        assertThat(markdown).contains("CALIBRATION_PROXY (Phase 5.3)");
        assertThat(markdown).contains("REAL nomic-embed-text (Phase 6.2)");
        assertThat(markdown).contains("## F1 by threshold");
        assertThat(markdown).contains("Candidate-generation recall is not measured");
    }

    private static List<WeightConfiguration> configurations() {
        return List.of(
                new WeightConfiguration("A - Current",
                        new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05)),
                new WeightConfiguration("B - Embedding-heavy",
                        new CalibrationWeights(0.70, 0.10, 0.05, 0.10, 0.05)));
    }

    private static List<PairSignals> signals(double positiveEmbedding, double negativeEmbedding) {
        return List.of(
                new PairSignals(1, 2, true, positiveEmbedding, 0.9, 0.0, 1.0, 0.8),
                new PairSignals(3, 4, true, positiveEmbedding, 0.8, 0.0, 1.0, 0.7),
                new PairSignals(5, 6, false, negativeEmbedding, 0.2, 0.0, 0.0, 0.2),
                new PairSignals(7, 8, false, negativeEmbedding, 0.1, 0.0, 0.0, 0.1));
    }
}
