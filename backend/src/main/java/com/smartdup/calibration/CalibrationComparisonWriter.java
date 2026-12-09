package com.smartdup.calibration;

import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Renders the apples-to-apples Phase 5.3 proxy vs Phase 6.2 real comparison.
 * Both reports must use the same dataset, seed, weights, evaluator and
 * threshold grid; only the embedding source differs.
 */
@Component
public class CalibrationComparisonWriter {

    public String toMarkdown(CalibrationReport proxy, CalibrationReport real) {
        StringBuilder out = new StringBuilder(8_192);
        out.append("# Phase 6.2 vs Phase 5.3 — embedding-source comparison\n\n");
        out.append("Both columns use the same labelled pairs, deterministic negative seed, ");
        out.append("field similarities, weight configurations, evaluator and threshold grid. ");
        out.append("Only the embedding signal differs: `CALIBRATION_PROXY` versus stored ");
        out.append("`nomic-embed-text` production vectors.\n\n");

        out.append("| Metric | CALIBRATION_PROXY (Phase 5.3) | REAL nomic-embed-text (Phase 6.2) |\n");
        out.append("| --- | ---: | ---: |\n");
        out.append("| Positive pairs | ").append(proxy.positivePairs())
                .append(" | ").append(real.positivePairs()).append(" |\n");
        out.append("| Negative pairs | ").append(proxy.negativePairs())
                .append(" | ").append(real.negativePairs()).append(" |\n");
        out.append("| Deterministic seed | ").append(proxy.seed())
                .append(" | ").append(real.seed()).append(" |\n");

        ThresholdEvaluation proxyBest = proxy.bestF1();
        ThresholdEvaluation realBest = real.bestF1();
        out.append("| Best-F1 threshold | ").append(fmt(proxyBest.threshold()))
                .append(" | ").append(fmt(realBest.threshold())).append(" |\n");
        out.append("| Best-F1 precision | ").append(fmt(proxyBest.metrics().precision()))
                .append(" | ").append(fmt(realBest.metrics().precision())).append(" |\n");
        out.append("| Best-F1 recall | ").append(fmt(proxyBest.metrics().recall()))
                .append(" | ").append(fmt(realBest.metrics().recall())).append(" |\n");
        out.append("| Best-F1 F1 | ").append(fmt(proxyBest.metrics().f1()))
                .append(" | ").append(fmt(realBest.metrics().f1())).append(" |\n");

        ThresholdEvaluation proxyReview = atReview(proxy);
        ThresholdEvaluation realReview = atReview(real);
        out.append("| At reference review threshold | ").append(fmt(proxy.reviewThreshold()))
                .append(" | ").append(fmt(real.reviewThreshold())).append(" |\n");
        out.append("| TP at review threshold | ").append(proxyReview.metrics().truePositives())
                .append(" | ").append(realReview.metrics().truePositives()).append(" |\n");
        out.append("| FP at review threshold | ").append(proxyReview.metrics().falsePositives())
                .append(" | ").append(realReview.metrics().falsePositives()).append(" |\n");
        out.append("| TN at review threshold | ").append(proxyReview.metrics().trueNegatives())
                .append(" | ").append(realReview.metrics().trueNegatives()).append(" |\n");
        out.append("| FN at review threshold | ").append(proxyReview.metrics().falseNegatives())
                .append(" | ").append(realReview.metrics().falseNegatives()).append(" |\n");
        out.append("| Precision at review threshold | ")
                .append(fmt(proxyReview.metrics().precision()))
                .append(" | ").append(fmt(realReview.metrics().precision())).append(" |\n");
        out.append("| Recall at review threshold | ").append(fmt(proxyReview.metrics().recall()))
                .append(" | ").append(fmt(realReview.metrics().recall())).append(" |\n");
        out.append("| F1 at review threshold | ").append(fmt(proxyReview.metrics().f1()))
                .append(" | ").append(fmt(realReview.metrics().f1())).append(" |\n");

        out.append("| Positive hybrid mean | ")
                .append(fmt(proxy.positiveHybridDistribution().mean()))
                .append(" | ").append(fmt(real.positiveHybridDistribution().mean())).append(" |\n");
        out.append("| Negative hybrid mean | ")
                .append(fmt(proxy.negativeHybridDistribution().mean()))
                .append(" | ").append(fmt(real.negativeHybridDistribution().mean())).append(" |\n");
        out.append("| Positive/negative overlap region | ")
                .append(proxy.overlapRegion()).append(" | ").append(real.overlapRegion()).append(" |\n");
        out.append("| Positive embedding-similarity mean | ")
                .append(fmt(fieldMean(proxy, "embeddingSimilarity", true)))
                .append(" | ").append(fmt(fieldMean(real, "embeddingSimilarity", true))).append(" |\n");
        out.append("| Negative embedding-similarity mean | ")
                .append(fmt(fieldMean(proxy, "embeddingSimilarity", false)))
                .append(" | ").append(fmt(fieldMean(real, "embeddingSimilarity", false))).append(" |\n\n");

        out.append("## F1 by threshold\n\n");
        out.append("| Threshold | Proxy precision | Proxy recall | Proxy F1 | Real precision | Real recall | Real F1 |\n");
        out.append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (ThresholdEvaluation proxyThreshold : proxy.currentWeightEvaluation().thresholds()) {
            ThresholdEvaluation realThreshold = at(real, proxyThreshold.threshold());
            out.append("| ").append(fmt(proxyThreshold.threshold()))
                    .append(" | ").append(fmt(proxyThreshold.metrics().precision()))
                    .append(" | ").append(fmt(proxyThreshold.metrics().recall()))
                    .append(" | ").append(fmt(proxyThreshold.metrics().f1()))
                    .append(" | ").append(fmt(realThreshold.metrics().precision()))
                    .append(" | ").append(fmt(realThreshold.metrics().recall()))
                    .append(" | ").append(fmt(realThreshold.metrics().f1()))
                    .append(" |\n");
        }
        out.append('\n');
        out.append("This is pair-level scoring evaluation. Candidate-generation recall is not ");
        out.append("measured by this comparison.\n\n");

        return out.toString();
    }

    private static ThresholdEvaluation atReview(CalibrationReport report) {
        return at(report, report.reviewThreshold());
    }

    private static ThresholdEvaluation at(CalibrationReport report, double threshold) {
        return report.currentWeightEvaluation().thresholds().stream()
                .filter(evaluation -> Double.compare(evaluation.threshold(), threshold) == 0)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("missing threshold " + threshold));
    }

    private static double fieldMean(CalibrationReport report, String field, boolean positive) {
        return report.fieldDistributions().stream()
                .filter(distribution -> field.equals(distribution.field()))
                .map(distribution -> positive ? distribution.positive() : distribution.negative())
                .map(ScoreDistribution::mean)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("missing field distribution " + field));
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
