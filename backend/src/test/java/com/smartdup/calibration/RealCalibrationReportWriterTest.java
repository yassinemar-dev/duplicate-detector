package com.smartdup.calibration;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RealCalibrationReportWriterTest {

    private final CalibrationEvaluator evaluator = new CalibrationEvaluator();
    private final RealCalibrationReportWriter writer = new RealCalibrationReportWriter();

    @Test
    void addsCoverageAndCurrentThresholdConfidenceBands() {
        CalibrationReport report = evaluator.evaluate(
                List.of(
                        new PairSignals(1, 2, true, 0.9, 0.9, 0.0, 1.0, 0.8),
                        new PairSignals(3, 4, false, 0.2, 0.1, 0.0, 0.0, 0.1)),
                List.of(new WeightConfiguration("A - Current",
                        new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05))),
                2, 1, 42L,
                "REAL_PRODUCTION_EMBEDDINGS (nomic-embed-text, 768 dims)", 0.70);
        RealCalibrationResult result = new RealCalibrationResult(
                report,
                new ConfidenceCounts(1, 0, 0),
                new ConfidenceCounts(0, 0, 1),
                0.85,
                0.70,
                new EmbeddingCoverage("nomic-embed-text", 768, 2, 2, 2, 2, 0, 0, 0, 0, 0, 0));

        String markdown = writer.toMarkdown(result);

        assertThat(markdown).contains("## Real embedding coverage");
        assertThat(markdown).contains("| Configured model | nomic-embed-text |");
        assertThat(markdown).contains("## Confidence using current production thresholds");
        assertThat(markdown).contains("HIGH >= 0.8500, MEDIUM >= 0.7000, LOW < 0.7000");
        assertThat(markdown).contains("| Known positives | 1 | 1 | 0 | 0 |");
        assertThat(markdown).contains("## Limitations");
    }
}
