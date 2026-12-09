package com.smartdup.calibration;

import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Renders a {@link CalibrationReport} as Markdown. Presentation values are
 * rounded to four decimals; all calculations and decisions use unrounded
 * doubles.
 */
@Component
public class CalibrationReportWriter {

    public String toMarkdown(CalibrationReport report) {
        boolean proxy = report.embeddingMode().startsWith("CALIBRATION_PROXY");
        StringBuilder out = new StringBuilder(16_384);
        out.append(proxy
                ? "# Phase 5.3 — Duplicate scoring calibration report\n\n"
                : "# Phase 6.2 — Real embedding calibration report\n\n");
        out.append("> **Embedding mode:** `").append(report.embeddingMode()).append("`\n>\n");
        if (proxy) {
            out.append("> Only customer 1 has a real `nomic-embed-text` production embedding. ");
            out.append("This calibration uses deterministic text-derived proxy embeddings for all ");
            out.append("evaluation customers. The results evaluate the scoring pipeline and field ");
            out.append("signals, but they do **not** validate real `nomic-embed-text` performance.\n\n");
        } else {
            out.append("> This evaluation reads the active stored `nomic-embed-text` production ");
            out.append("embeddings for all evaluation customers. No `CALIBRATION_PROXY` vector and no ");
            out.append("Ollama call is used. The results validate the scoring pipeline against real ");
            out.append("production embeddings, subject to the limitations below.\n\n");
        }

        out.append("## Dataset\n\n");
        out.append("| Item | Value |\n| --- | ---: |\n");
        out.append("| Customers | ").append(report.totalCustomers()).append(" |\n");
        out.append("| Labelled seed duplicates | ").append(report.labelledDuplicates()).append(" |\n");
        out.append("| Positive pairs (`duplicate -> original_id`) | ").append(report.positivePairs()).append(" |\n");
        out.append("| Sampled negative pairs | ").append(report.negativePairs()).append(" |\n");
        out.append("| Deterministic negative seed | ").append(report.seed()).append(" |\n");
        out.append("| Reference review threshold | ").append(fmt(report.reviewThreshold())).append(" |\n\n");
        out.append("Negatives are sampled uniformly from the full customer population with ");
        out.append("rejection of self-pairs, same known identity, known positive pairs and duplicate ");
        out.append("pairs. They are assumed negatives, not manually adjudicated non-duplicates.\n\n");

        out.append("## Threshold evaluation — current weights\n\n");
        out.append("| Threshold | Precision | Recall | F1 | Accuracy | Specificity | FPR | FNR | TP | FP | TN | FN |\n");
        out.append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (ThresholdEvaluation evaluation : report.currentWeightEvaluation().thresholds()) {
            ClassificationMetrics metrics = evaluation.metrics();
            out.append("| ").append(fmt(evaluation.threshold()))
                    .append(" | ").append(fmt(metrics.precision()))
                    .append(" | ").append(fmt(metrics.recall()))
                    .append(" | ").append(fmt(metrics.f1()))
                    .append(" | ").append(fmt(metrics.accuracy()))
                    .append(" | ").append(fmt(metrics.specificity()))
                    .append(" | ").append(fmt(metrics.falsePositiveRate()))
                    .append(" | ").append(fmt(metrics.falseNegativeRate()))
                    .append(" | ").append(metrics.truePositives())
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.trueNegatives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" |\n");
        }
        out.append('\n');

        out.append("### Current-weight operating points\n\n");
        out.append("| Selection | Threshold | Precision | Recall | F1 | TP | FP | TN | FN |\n");
        out.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        appendOperatingPoint(out, "Best F1", report.bestF1());
        appendOperatingPoint(out, "Best precision", report.bestPrecision());
        appendOperatingPoint(out, "Best recall", report.bestRecall());
        appendOperatingPoint(out, "At reference review threshold", report.currentWeightEvaluation().atReviewThreshold());
        out.append('\n');

        out.append("## Weight evaluation\n\n");
        out.append("Weights are embedding/name/email/phone/address percentages. Each configuration ");
        out.append("is evaluated over the full threshold grid; the table shows its best-F1 point.\n\n");
        out.append("| Configuration | Weights | Best F1 threshold | Precision | Recall | F1 | FP | FN |\n");
        out.append("| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (WeightEvaluation evaluation : report.weightEvaluations()) {
            ClassificationMetrics metrics = evaluation.bestF1().metrics();
            out.append("| ").append(evaluation.configuration().label())
                    .append(" | ").append(weights(evaluation.configuration().weights()))
                    .append(" | ").append(fmt(evaluation.bestF1().threshold()))
                    .append(" | ").append(fmt(metrics.precision()))
                    .append(" | ").append(fmt(metrics.recall()))
                    .append(" | ").append(fmt(metrics.f1()))
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" |\n");
        }
        out.append('\n');
        out.append("Best configuration by best-F1 (ties keep the earlier configuration): **")
                .append(report.bestWeightEvaluation().configuration().label()).append("**, ")
                .append(weights(report.bestWeightEvaluation().configuration().weights()))
                .append(".\n\n");

        out.append("### Weight configurations at the reference review threshold (")
                .append(fmt(report.reviewThreshold())).append(")\n\n");
        out.append("| Configuration | Precision | Recall | F1 | TP | FP | TN | FN |\n");
        out.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (WeightEvaluation evaluation : report.weightEvaluations()) {
            ClassificationMetrics metrics = evaluation.atReviewThreshold().metrics();
            out.append("| ").append(evaluation.configuration().label())
                    .append(" | ").append(fmt(metrics.precision()))
                    .append(" | ").append(fmt(metrics.recall()))
                    .append(" | ").append(fmt(metrics.f1()))
                    .append(" | ").append(metrics.truePositives())
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.trueNegatives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" |\n");
        }
        out.append('\n');

        out.append("## Hybrid-score distributions — current weights\n\n");
        out.append("| Group | Count | Min | Max | Mean | Median | P25 | P75 |\n");
        out.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        appendDistribution(out, "Known positives", report.positiveHybridDistribution());
        appendDistribution(out, "Sampled negatives", report.negativeHybridDistribution());
        out.append('\n');
        out.append("Positive/negative overlap region: **").append(report.overlapRegion()).append("**.\n\n");

        out.append("## Field signal distributions\n\n");
        out.append("| Signal | Group | Mean | Median | P25 | P75 |\n");
        out.append("| --- | --- | ---: | ---: | ---: | ---: |\n");
        for (FieldDistributions field : report.fieldDistributions()) {
            appendFieldDistribution(out, field.field(), "positive", field.positive());
            appendFieldDistribution(out, field.field(), "negative", field.negative());
        }
        out.append('\n');

        out.append("## Limitations\n\n");
        if (proxy) {
            out.append("- Proxy embeddings are lexical, not semantic, and are not `nomic-embed-text`.\n");
            out.append("- Only one real production embedding exists, so production-model calibration ");
            out.append("cannot be performed without generating the remaining embeddings.\n");
        } else {
            out.append("- The embedding signal is the real stored production vector; no calibration ");
            out.append("proxy was used in this evaluation.\n");
            out.append("- All ").append(report.totalCustomers()).append(" customers were covered by active ");
            out.append("production embeddings at evaluation time; the coverage table records the check.\n");
        }
        out.append("- Negatives are sampled assumed negatives from different known identities, not ");
        out.append("human-adjudicated non-duplicates.\n");
        out.append("- Pair-level evaluation assumes the candidate pair is already retrieved; it does ");
        out.append("not measure all-pairs candidate-generation recall.\n");
        out.append("- The sample is synthetic and the negative sample is finite; differences between ");
        out.append("weight configurations may not be statistically significant.\n");
        out.append("- No production scoring configuration was changed by this report.\n");

        return out.toString();
    }

    private static void appendOperatingPoint(StringBuilder out,
                                             String label,
                                             ThresholdEvaluation evaluation) {
        ClassificationMetrics metrics = evaluation.metrics();
        out.append("| ").append(label)
                .append(" | ").append(fmt(evaluation.threshold()))
                .append(" | ").append(fmt(metrics.precision()))
                .append(" | ").append(fmt(metrics.recall()))
                .append(" | ").append(fmt(metrics.f1()))
                .append(" | ").append(metrics.truePositives())
                .append(" | ").append(metrics.falsePositives())
                .append(" | ").append(metrics.trueNegatives())
                .append(" | ").append(metrics.falseNegatives())
                .append(" |\n");
    }

    private static void appendDistribution(StringBuilder out,
                                           String label,
                                           ScoreDistribution distribution) {
        out.append("| ").append(label)
                .append(" | ").append(distribution.count())
                .append(" | ").append(fmt(distribution.min()))
                .append(" | ").append(fmt(distribution.max()))
                .append(" | ").append(fmt(distribution.mean()))
                .append(" | ").append(fmt(distribution.median()))
                .append(" | ").append(fmt(distribution.p25()))
                .append(" | ").append(fmt(distribution.p75()))
                .append(" |\n");
    }

    private static void appendFieldDistribution(StringBuilder out,
                                                String field,
                                                String group,
                                                ScoreDistribution distribution) {
        out.append("| ").append(field)
                .append(" | ").append(group)
                .append(" | ").append(fmt(distribution.mean()))
                .append(" | ").append(fmt(distribution.median()))
                .append(" | ").append(fmt(distribution.p25()))
                .append(" | ").append(fmt(distribution.p75()))
                .append(" |\n");
    }

    private static String weights(CalibrationWeights weights) {
        return Math.round(weights.embedding() * 100) + "/"
                + Math.round(weights.name() * 100) + "/"
                + Math.round(weights.email() * 100) + "/"
                + Math.round(weights.phone() * 100) + "/"
                + Math.round(weights.address() * 100);
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
