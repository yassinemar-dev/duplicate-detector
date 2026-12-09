package com.smartdup.guardrailvalidation;

/** Aggregate stability of the evaluated guardrail across negative seeds. */
public record SeedStability(int seedCount,
                            double meanPrecision,
                            double meanRecall,
                            double meanF1,
                            long minFalsePositives,
                            long maxFalsePositives,
                            long totalFalsePositives,
                            long minTruePositives,
                            long maxTruePositives) {
}
