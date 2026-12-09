package com.smartdup.duplicatepersistence;

import com.smartdup.dto.DuplicateConfidence;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DuplicateValidationEvaluatorTest {

    @Test
    void reportsTruePositivesFalsePositivesAndFalseNegatives() {
        DuplicatePairKey tp = DuplicatePairKey.of(1L, 2L);
        DuplicatePairKey fp = DuplicatePairKey.of(3L, 4L);
        DuplicatePairKey fn = DuplicatePairKey.of(5L, 6L);

        ValidationResult result = DuplicateValidationEvaluator.evaluate(
                List.of(pair(tp), pair(fp)),
                List.of(tp, fn),
                Set.of(1L, 2L, 3L, 4L, 5L, 6L),
                2);

        assertThat(result.truePositives()).isEqualTo(1);
        assertThat(result.falsePositives()).isEqualTo(1);
        assertThat(result.falseNegatives()).isEqualTo(1);
        assertThat(result.predictedPairs()).isEqualTo(2);
        assertThat(result.acceptable()).isFalse();
        assertThat(result.issues()).anySatisfy(issue ->
                assertThat(issue).contains("outside the labelled duplicate set"));
    }

    @Test
    void acceptsCompleteZeroFalsePositiveValidation() {
        DuplicatePairKey key = DuplicatePairKey.of(10L, 20L);

        ValidationResult result = DuplicateValidationEvaluator.evaluate(
                List.of(pair(key)),
                List.of(key),
                Set.of(10L, 20L),
                1);

        assertThat(result.acceptable()).isTrue();
        assertThat(result.issues()).isEmpty();
        assertThat(result.falsePositives()).isZero();
        assertThat(result.falseNegatives()).isZero();
        assertThat(result.precision()).isEqualTo(1.0);
        assertThat(result.recall()).isEqualTo(1.0);
        assertThat(result.f1()).isEqualTo(1.0);
    }

    @Test
    void detectsDuplicateKeysAndInvalidCustomerIds() {
        DuplicatePairKey key = DuplicatePairKey.of(1L, 2L);

        ValidationResult result = DuplicateValidationEvaluator.evaluate(
                List.of(pair(key), pair(key)),
                List.of(key),
                Set.of(1L),
                1);

        assertThat(result.duplicatePairKeys()).isEqualTo(1);
        assertThat(result.invalidCustomerIds()).isEqualTo(2);
        assertThat(result.acceptable()).isFalse();
    }

    @Test
    void rejectsIncompleteLabelledSet() {
        DuplicatePairKey key = DuplicatePairKey.of(1L, 2L);

        ValidationResult result = DuplicateValidationEvaluator.evaluate(
                List.of(pair(key)),
                List.of(key),
                Set.of(1L, 2L),
                2);

        assertThat(result.acceptable()).isFalse();
        assertThat(result.issues()).anySatisfy(issue ->
                assertThat(issue).contains("Expected 2 labelled relationships"));
    }

    private static QualifyingDuplicatePair pair(DuplicatePairKey key) {
        return new QualifyingDuplicatePair(
                key,
                key.firstCustomerId(),
                key.secondCustomerId(),
                0.9, 0.9, 0.9, 0.9, 0.9,
                0.9,
                DuplicateConfidence.HIGH);
    }
}
