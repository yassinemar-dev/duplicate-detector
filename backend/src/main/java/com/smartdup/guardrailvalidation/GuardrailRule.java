package com.smartdup.guardrailvalidation;

/**
 * Offline decision rule evaluated by Phase 6.4.1.
 *
 * <p>This class does not score customers. It only applies an evidence predicate
 * to signals that were produced by the existing production scoring services.</p>
 */
public record GuardrailRule(String label,
                            double hybridScoreThreshold,
                            boolean phoneEvidence,
                            boolean emailEvidence,
                            boolean addressEvidence,
                            double addressSimilarityThreshold) {

    public GuardrailRule {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be blank");
        }
        requireUnit("hybridScoreThreshold", hybridScoreThreshold);
        requireUnit("addressSimilarityThreshold", addressSimilarityThreshold);
    }

    /** Production rule: score alone, with no extra evidence branch. */
    public static GuardrailRule scoreOnly(String label, double hybridScoreThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, false, false, false, 0.0);
    }

    /** Proposed guardrail: phone OR email OR sufficiently similar address. */
    public static GuardrailRule proposed(String label,
                                         double hybridScoreThreshold,
                                         double addressSimilarityThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, true, true, true,
                addressSimilarityThreshold);
    }

    public static GuardrailRule phoneOnly(String label, double hybridScoreThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, true, false, false, 0.0);
    }

    public static GuardrailRule emailOnly(String label, double hybridScoreThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, false, true, false, 0.0);
    }

    public static GuardrailRule addressOnly(String label,
                                            double hybridScoreThreshold,
                                            double addressSimilarityThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, false, false, true,
                addressSimilarityThreshold);
    }

    public static GuardrailRule phoneOrAddress(String label,
                                               double hybridScoreThreshold,
                                               double addressSimilarityThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, true, false, true,
                addressSimilarityThreshold);
    }

    public static GuardrailRule emailOrAddress(String label,
                                               double hybridScoreThreshold,
                                               double addressSimilarityThreshold) {
        return new GuardrailRule(label, hybridScoreThreshold, false, true, true,
                addressSimilarityThreshold);
    }

    /**
     * Returns {@code true} when both the score condition and at least one
     * enabled evidence component are satisfied. A rule with no evidence
     * components is the score-only production rule.
     */
    public boolean matches(GuardrailPair pair) {
        if (pair.hybridScore() < hybridScoreThreshold) {
            return false;
        }
        if (!phoneEvidence && !emailEvidence && !addressEvidence) {
            return true;
        }
        return (phoneEvidence && pair.phoneSimilarity() > 0.0)
                || (emailEvidence && pair.emailSimilarity() > 0.0)
                || (addressEvidence
                    && pair.addressSimilarity() >= addressSimilarityThreshold);
    }

    public String expression() {
        if (!phoneEvidence && !emailEvidence && !addressEvidence) {
            return "hybridScore >= " + hybridScoreThreshold;
        }
        StringBuilder expression = new StringBuilder("hybridScore >= ")
                .append(hybridScoreThreshold)
                .append(" AND (");
        boolean first = true;
        if (phoneEvidence) {
            expression.append("phoneSimilarity > 0");
            first = false;
        }
        if (emailEvidence) {
            if (!first) {
                expression.append(" OR ");
            }
            expression.append("emailSimilarity > 0");
            first = false;
        }
        if (addressEvidence) {
            if (!first) {
                expression.append(" OR ");
            }
            expression.append("addressSimilarity >= ")
                    .append(addressSimilarityThreshold);
        }
        return expression.append(')').toString();
    }

    private static void requireUnit(String name, double value) {
        if (!Double.isFinite(value) || value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException(name + " must be in [0, 1]");
        }
    }
}
