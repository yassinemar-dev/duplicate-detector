package com.smartdup.guardrailvalidation;

import java.util.List;

/** Confusion matrix and derived rates for one offline guardrail rule. */
public record GuardrailMetrics(long truePositives,
                               long falsePositives,
                               long falseNegatives,
                               long trueNegatives) {

    public GuardrailMetrics {
        if (truePositives < 0 || falsePositives < 0
                || falseNegatives < 0 || trueNegatives < 0) {
            throw new IllegalArgumentException("confusion counts must be non-negative");
        }
    }

    public static GuardrailMetrics from(List<GuardrailPair> pairs, GuardrailRule rule) {
        long tp = 0;
        long fp = 0;
        long fn = 0;
        long tn = 0;
        for (GuardrailPair pair : pairs) {
            boolean predicted = rule.matches(pair);
            if (pair.positive()) {
                if (predicted) {
                    tp++;
                } else {
                    fn++;
                }
            } else if (predicted) {
                fp++;
            } else {
                tn++;
            }
        }
        return new GuardrailMetrics(tp, fp, fn, tn);
    }

    public long total() {
        return truePositives + falsePositives + falseNegatives + trueNegatives;
    }

    public long positives() {
        return truePositives + falseNegatives;
    }

    public long negatives() {
        return falsePositives + trueNegatives;
    }

    public double precision() {
        return divide(truePositives, truePositives + falsePositives);
    }

    /** Identical to recall; reported explicitly because the task asks for it. */
    public double positiveCoverage() {
        return recall();
    }

    public double recall() {
        return divide(truePositives, truePositives + falseNegatives);
    }

    public double f1() {
        double precision = precision();
        double recall = recall();
        return precision + recall == 0.0
                ? 0.0
                : 2.0 * precision * recall / (precision + recall);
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
