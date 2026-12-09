package com.smartdup.guardrailvalidation;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class GuardrailEvaluatorTest {

    private static final List<GuardrailPair> PAIRS = List.of(
            pair(1, true, 0.72, 0.8, 0.0, 0.2),
            pair(2, true, 0.72, 0.0, 0.0, 0.4),
            pair(3, false, 0.75, 0.0, 0.0, 0.1),
            pair(4, false, 0.75, 0.0, 0.0, 0.8),
            pair(5, false, 0.60, 1.0, 0.0, 0.0),
            pair(6, true, 0.60, 0.0, 1.0, 0.0));

    private final GuardrailRule current = GuardrailRule.scoreOnly("PRODUCTION RULE", 0.70);
    private final GuardrailRule proposed = GuardrailRule.proposed("EVALUATED RULE", 0.70, 0.70);

    @Test
    void evaluatesProductionRuleAndProposedGuardrailDifferently() {
        GuardrailMetrics currentMetrics = GuardrailEvaluator.evaluate(PAIRS, current).metrics();
        GuardrailMetrics proposedMetrics = GuardrailEvaluator.evaluate(PAIRS, proposed).metrics();

        assertThat(currentMetrics.truePositives()).isEqualTo(2);
        assertThat(currentMetrics.falsePositives()).isEqualTo(2);
        assertThat(currentMetrics.falseNegatives()).isEqualTo(1);
        assertThat(currentMetrics.trueNegatives()).isEqualTo(1);

        assertThat(proposedMetrics.truePositives()).isEqualTo(1);
        assertThat(proposedMetrics.falsePositives()).isEqualTo(1);
        assertThat(proposedMetrics.falseNegatives()).isEqualTo(2);
        assertThat(proposedMetrics.trueNegatives()).isEqualTo(2);
    }

    @Test
    void reportsPrecisionRecallAndDerivedRates() {
        GuardrailMetrics metrics = GuardrailEvaluator.evaluate(PAIRS, current).metrics();

        assertThat(metrics.precision()).isCloseTo(0.5, within(1e-12));
        assertThat(metrics.recall()).isCloseTo(2.0 / 3.0, within(1e-12));
        assertThat(metrics.f1()).isCloseTo(0.5714285714, within(1e-9));
        assertThat(metrics.positiveCoverage()).isEqualTo(metrics.recall());
        assertThat(metrics.falsePositiveRate()).isCloseTo(2.0 / 3.0, within(1e-12));
        assertThat(metrics.falseNegativeRate()).isCloseTo(1.0 / 3.0, within(1e-12));
    }

    @Test
    void evaluatesEveryAddressThresholdInTheSweep() {
        List<RuleEvaluation> sweep = GuardrailEvaluator.addressSweep(
                PAIRS, 0.70, List.of(0.50, 0.70, 0.80));

        assertThat(sweep).hasSize(3);
        assertThat(sweep).extracting(evaluation -> evaluation.rule().addressSimilarityThreshold())
                .containsExactly(0.50, 0.70, 0.80);
        assertThat(sweep).allSatisfy(evaluation ->
                assertThat(evaluation.rule().hybridScoreThreshold()).isEqualTo(0.70));
    }

    @Test
    void evaluatesAllSixAblations() {
        List<RuleEvaluation> ablations = GuardrailEvaluator.ablations(PAIRS, 0.70, 0.70);

        assertThat(ablations).hasSize(6);
        assertThat(ablations).extracting(evaluation -> evaluation.rule().label())
                .containsExactly(
                        "A: phone only",
                        "B: email only",
                        "C: address only, address >= 0.70",
                        "D: phone OR address, address >= 0.70",
                        "E: email OR address, address >= 0.70",
                        "F: phone OR email OR address, address >= 0.70");
        assertThat(ablations.get(0).rule().matches(pair(10, true, 0.75, 0.0, 1.0, 0.0))).isFalse();
        assertThat(ablations.get(1).rule().matches(pair(11, true, 0.75, 0.0, 1.0, 0.0))).isTrue();
        assertThat(ablations.get(2).rule().matches(pair(12, true, 0.75, 0.0, 0.0, 0.8))).isTrue();
    }

    @Test
    void ruleExpressionsDistinguishEvaluatedAndProductionRules() {
        assertThat(current.expression()).isEqualTo("hybridScore >= 0.7");
        assertThat(proposed.expression()).isEqualTo(
                "hybridScore >= 0.7 AND (phoneSimilarity > 0 OR emailSimilarity > 0 "
                        + "OR addressSimilarity >= 0.7)");
    }

    private static GuardrailPair pair(long id,
                                      boolean positive,
                                      double hybrid,
                                      double phone,
                                      double email,
                                      double address) {
        return new GuardrailPair(id, id + 100, positive,
                0.95, 0.9, email, phone, address, hybrid);
    }
}
