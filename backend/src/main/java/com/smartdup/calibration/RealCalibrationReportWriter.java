package com.smartdup.calibration;

import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Adds real-embedding coverage and current-threshold confidence bands to the
 * shared calibration report. The pair-level tables are rendered by
 * {@link CalibrationReportWriter} so the methodology stays identical to
 * Phase 5.3.
 */
@Component
public class RealCalibrationReportWriter {

    private final CalibrationReportWriter delegate = new CalibrationReportWriter();

    public String toMarkdown(RealCalibrationResult result) {
        String core = delegate.toMarkdown(result.report());
        String extra = extraSections(result);
        int limitations = core.indexOf("## Limitations");
        if (limitations < 0) {
            return core + extra;
        }
        return core.substring(0, limitations) + extra + core.substring(limitations);
    }

    private static String extraSections(RealCalibrationResult result) {
        EmbeddingCoverage coverage = result.coverage();
        ConfidenceCounts positives = result.positiveConfidence();
        ConfidenceCounts negatives = result.negativeConfidence();

        StringBuilder out = new StringBuilder(4_096);
        out.append("## Real embedding coverage\n\n");
        out.append("| Check | Value |\n| --- | ---: |\n");
        out.append("| Configured model | ").append(coverage.model()).append(" |\n");
        out.append("| Expected dimensions | ").append(coverage.expectedDimensions()).append(" |\n");
        out.append("| Customers | ").append(coverage.customers()).append(" |\n");
        out.append("| Total embedding rows | ").append(coverage.totalEmbeddingRows()).append(" |\n");
        out.append("| Active production rows for configured model | ")
                .append(coverage.activeProductionRows()).append(" |\n");
        out.append("| Customers with active production embedding | ")
                .append(coverage.customersWithActiveProductionEmbedding()).append(" |\n");
        out.append("| Customers missing active production embedding | ")
                .append(coverage.customersMissingActiveProductionEmbedding()).append(" |\n");
        out.append("| Duplicate active customers | ")
                .append(coverage.duplicateActiveCustomers()).append(" |\n");
        out.append("| Wrong-model active rows | ").append(coverage.wrongModelRows()).append(" |\n");
        out.append("| Wrong-dimension rows | ").append(coverage.wrongDimensionRows()).append(" |\n");
        out.append("| Invalid-vector rows | ").append(coverage.invalidVectorRows()).append(" |\n");
        out.append("| Invalid-hash rows | ").append(coverage.invalidHashRows()).append(" |\n\n");

        out.append("## Confidence using current production thresholds\n\n");
        out.append("HIGH >= ").append(fmt(result.highThreshold()))
                .append(", MEDIUM >= ").append(fmt(result.mediumThreshold()))
                .append(", LOW < ").append(fmt(result.mediumThreshold())).append(".\n\n");
        out.append("| Group | Count | HIGH | MEDIUM | LOW |\n");
        out.append("| --- | ---: | ---: | ---: | ---: |\n");
        out.append("| Known positives | ").append(positives.total())
                .append(" | ").append(positives.high())
                .append(" | ").append(positives.medium())
                .append(" | ").append(positives.low()).append(" |\n");
        out.append("| Sampled negatives | ").append(negatives.total())
                .append(" | ").append(negatives.high())
                .append(" | ").append(negatives.medium())
                .append(" | ").append(negatives.low()).append(" |\n\n");

        return out.toString();
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
