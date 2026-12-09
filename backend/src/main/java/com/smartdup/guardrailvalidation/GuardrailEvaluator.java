package com.smartdup.guardrailvalidation;

import java.util.List;
import java.util.Locale;

/**
 * Pure rule evaluation. It consumes already-scored pairs and never reads the
 * database, calls a model or changes configuration.
 */
public final class GuardrailEvaluator {

    private GuardrailEvaluator() {
    }

    public static RuleEvaluation evaluate(List<GuardrailPair> pairs, GuardrailRule rule) {
        return new RuleEvaluation(rule, GuardrailMetrics.from(pairs, rule));
    }

    public static List<RuleEvaluation> addressSweep(List<GuardrailPair> pairs,
                                                    double hybridScoreThreshold,
                                                    List<Double> addressThresholds) {
        return addressThresholds.stream()
                .map(threshold -> evaluate(pairs, GuardrailRule.proposed(
                        "Proposed guardrail, address >= " + format(threshold),
                        hybridScoreThreshold, threshold)))
                .toList();
    }

    public static List<RuleEvaluation> ablations(List<GuardrailPair> pairs,
                                                 double hybridScoreThreshold,
                                                 double addressThreshold) {
        String suffix = ", address >= " + format(addressThreshold);
        return List.of(
                evaluate(pairs, GuardrailRule.phoneOnly("A: phone only", hybridScoreThreshold)),
                evaluate(pairs, GuardrailRule.emailOnly("B: email only", hybridScoreThreshold)),
                evaluate(pairs, GuardrailRule.addressOnly(
                        "C: address only" + suffix, hybridScoreThreshold, addressThreshold)),
                evaluate(pairs, GuardrailRule.phoneOrAddress(
                        "D: phone OR address" + suffix, hybridScoreThreshold, addressThreshold)),
                evaluate(pairs, GuardrailRule.emailOrAddress(
                        "E: email OR address" + suffix, hybridScoreThreshold, addressThreshold)),
                evaluate(pairs, GuardrailRule.proposed(
                        "F: phone OR email OR address" + suffix,
                        hybridScoreThreshold, addressThreshold)));
    }

    public static String format(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }
}
