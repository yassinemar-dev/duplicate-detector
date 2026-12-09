package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CalibrationReportWriterTest {

    private final CalibrationReportWriter writer = new CalibrationReportWriter();
    private final CalibrationEvaluator evaluator = new CalibrationEvaluator();

    @Test
    void clearlyDistinguishesProxyCalibrationFromProductionEmbeddings() {
        String markdown = writer.toMarkdown(evaluate(CalibrationService.EMBEDDING_MODE));

        assertThat(markdown).contains("CALIBRATION_PROXY");
        assertThat(markdown).contains("NOT nomic-embed-text");
        assertThat(markdown).contains("Only customer 1 has a real `nomic-embed-text` production embedding");
        assertThat(markdown).contains("do **not** validate real `nomic-embed-text` performance");
    }

    @Test
    void rendersThresholdWeightAndDistributionTables() {
        String markdown = writer.toMarkdown(evaluate(CalibrationService.EMBEDDING_MODE));

        assertThat(markdown).contains("| Threshold | Precision | Recall | F1 |");
        assertThat(markdown).contains("| 0.5000 |");
        assertThat(markdown).contains("| 0.9500 |");
        assertThat(markdown).contains("A - Current");
        assertThat(markdown).contains("B - Embedding-heavy");
        assertThat(markdown).contains("C - Field-balanced");
        assertThat(markdown).contains("D - Identity-heavy");
        assertThat(markdown).contains("Positive/negative overlap region:");
        assertThat(markdown).contains("## Field signal distributions");
        assertThat(markdown).contains("## Limitations");
    }

    @Test
    void clearlyDistinguishesRealEmbeddingEvaluationFromProxyCalibration() {
        String markdown = writer.toMarkdown(evaluate(
                "REAL_PRODUCTION_EMBEDDINGS (nomic-embed-text, 768 dims; CALIBRATION_PROXY NOT used)"));

        assertThat(markdown).contains("Phase 6.2");
        assertThat(markdown).contains("REAL_PRODUCTION_EMBEDDINGS");
        assertThat(markdown).contains("No `CALIBRATION_PROXY` vector");
        assertThat(markdown).doesNotContain("Only customer 1 has a real");
        assertThat(markdown).doesNotContain("do **not** validate real");
    }

    private CalibrationReport evaluate(String embeddingMode) {
        List<WeightConfiguration> configurations = List.of(
                new WeightConfiguration("A - Current",
                        new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05)),
                new WeightConfiguration("B - Embedding-heavy",
                        new CalibrationWeights(0.70, 0.10, 0.05, 0.10, 0.05)),
                new WeightConfiguration("C - Field-balanced",
                        new CalibrationWeights(0.50, 0.20, 0.10, 0.15, 0.05)),
                new WeightConfiguration("D - Identity-heavy",
                        new CalibrationWeights(0.40, 0.20, 0.15, 0.20, 0.05)));
        List<PairSignals> signals = List.of(
                new PairSignals(1, 2, true, 1.0, 1.0, 1.0, 1.0, 1.0),
                new PairSignals(3, 4, true, 0.9, 0.8, 1.0, 1.0, 1.0),
                new PairSignals(5, 6, false, 0.1, 0.1, 0.0, 0.0, 0.0),
                new PairSignals(7, 8, false, 0.0, 0.0, 0.0, 0.0, 0.0));
        return evaluator.evaluate(signals, configurations, 8, 2, 42L, embeddingMode, 0.70);
    }
}
