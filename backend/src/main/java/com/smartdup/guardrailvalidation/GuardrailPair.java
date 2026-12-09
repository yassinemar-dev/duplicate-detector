package com.smartdup.guardrailvalidation;

/**
 * One labelled pair with the exact signals produced by production scoring.
 * No field or hybrid score is recomputed here.
 */
public record GuardrailPair(long leftId,
                            long rightId,
                            boolean positive,
                            double embeddingSimilarity,
                            double nameSimilarity,
                            double emailSimilarity,
                            double phoneSimilarity,
                            double addressSimilarity,
                            double hybridScore) {

    public GuardrailPair {
        requireUnit("embeddingSimilarity", embeddingSimilarity);
        requireUnit("nameSimilarity", nameSimilarity);
        requireUnit("emailSimilarity", emailSimilarity);
        requireUnit("phoneSimilarity", phoneSimilarity);
        requireUnit("addressSimilarity", addressSimilarity);
        requireUnit("hybridScore", hybridScore);
    }

    private static void requireUnit(String name, double value) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(name + " must be in [0, 1]");
        }
    }
}
