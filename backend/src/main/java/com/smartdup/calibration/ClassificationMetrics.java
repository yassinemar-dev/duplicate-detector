package com.smartdup.calibration;

import java.util.List;

/**
 * Confusion-matrix metrics for one threshold. All ratios return {@code 0.0}
 * when their denominator is zero; no intermediate value is rounded.
 */
public record ClassificationMetrics(long truePositives,
                                    long falsePositives,
                                    long trueNegatives,
                                    long falseNegatives) {

    public ClassificationMetrics {
        if (truePositives < 0 || falsePositives < 0
                || trueNegatives < 0 || falseNegatives < 0) {
            throw new IllegalArgumentException("confusion-matrix counts must be non-negative");
        }
    }

    public static ClassificationMetrics from(List<ScoredPair> pairs, double threshold) {
        if (pairs == null) {
            throw new IllegalArgumentException("pairs must not be null");
        }
        long tp = 0;
        long fp = 0;
        long tn = 0;
        long fn = 0;
        for (ScoredPair pair : pairs) {
            boolean predictedPositive = pair.score() >= threshold;
            if (pair.positive()) {
                if (predictedPositive) {
                    tp++;
                } else {
                    fn++;
                }
            } else {
                if (predictedPositive) {
                    fp++;
                } else {
                    tn++;
                }
            }
        }
        return new ClassificationMetrics(tp, fp, tn, fn);
    }

    public long total() {
        return truePositives + falsePositives + trueNegatives + falseNegatives;
    }

    public double precision() {
        return divide(truePositives, truePositives + falsePositives);
    }

    public double recall() {
        return divide(truePositives, truePositives + falseNegatives);
    }

    public double f1() {
        double precision = precision();
        double recall = recall();
        if (precision + recall == 0.0) {
            return 0.0;
        }
        return 2.0 * precision * recall / (precision + recall);
    }

    public double accuracy() {
        return divide(truePositives + trueNegatives, total());
    }

    public double specificity() {
        return divide(trueNegatives, trueNegatives + falsePositives);
    }

    public double falsePositiveRate() {
        return divide(falsePositives, falsePositives + trueNegatives);
    }

    public double falseNegativeRate() {
        return divide(falseNegatives, falseNegatives + truePositives);
    }

    private static double divide(double numerator, double denominator) {
        return denominator == 0.0 ? 0.0 : numerator / denominator;
    }
}
