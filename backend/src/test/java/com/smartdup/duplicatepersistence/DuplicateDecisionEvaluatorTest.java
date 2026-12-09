package com.smartdup.duplicatepersistence;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.DuplicateConfidence;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DuplicateDecisionEvaluatorTest {

    private static final double THRESHOLD = 0.70;

    @Test
    void persistsScoresAtThresholdAndRejectsScoresBelowThreshold() {
        Map<DuplicatePairKey, QualifyingDuplicatePair> decisions =
                DuplicateDecisionEvaluator.decide(1L, List.of(
                        candidate(2L, 0.6999),
                        candidate(3L, 0.7000),
                        candidate(4L, 0.9000)), THRESHOLD);

        assertThat(decisions).hasSize(2);
        assertThat(decisions.keySet()).containsExactly(
                DuplicatePairKey.of(1L, 3L),
                DuplicatePairKey.of(1L, 4L));
    }

    @Test
    void deduplicatesReversedPairDiscovery() {
        Map<DuplicatePairKey, QualifyingDuplicatePair> forward =
                DuplicateDecisionEvaluator.decide(10L, List.of(candidate(20L, 0.88)), THRESHOLD);
        Map<DuplicatePairKey, QualifyingDuplicatePair> reverse =
                DuplicateDecisionEvaluator.decide(20L, List.of(candidate(10L, 0.88)), THRESHOLD);

        DuplicatePairKey expected = DuplicatePairKey.of(10L, 20L);
        assertThat(forward).containsOnlyKeys(expected);
        assertThat(reverse).containsOnlyKeys(expected);
        assertThat(forward.get(expected).sourceCustomerId()).isEqualTo(10L);
        assertThat(reverse.get(expected).sourceCustomerId()).isEqualTo(20L);

        QualifyingDuplicatePair preferred = DuplicateDecisionEvaluator.prefer(
                reverse.get(expected), forward.get(expected));
        assertThat(preferred.sourceCustomerId()).isEqualTo(10L);
    }

    @Test
    void keepsHigherScoreWhenTheSamePairIsDiscoveredTwice() {
        DuplicatePairKey key = DuplicatePairKey.of(10L, 20L);
        QualifyingDuplicatePair lower = new QualifyingDuplicatePair(
                key, 10L, 20L, 0.9, 0.9, 0.9, 0.9, 0.9, 0.70, DuplicateConfidence.MEDIUM);
        QualifyingDuplicatePair higher = new QualifyingDuplicatePair(
                key, 20L, 10L, 0.9, 0.9, 0.9, 0.9, 0.9, 0.85, DuplicateConfidence.HIGH);

        assertThat(DuplicateDecisionEvaluator.prefer(lower, higher)).isEqualTo(higher);
        assertThat(DuplicateDecisionEvaluator.prefer(higher, lower)).isEqualTo(higher);
    }

    @Test
    void ignoresSelfCandidateEvenIfScoredHigh() {
        Map<DuplicatePairKey, QualifyingDuplicatePair> decisions =
                DuplicateDecisionEvaluator.decide(5L, List.of(candidate(5L, 0.99)), THRESHOLD);

        assertThat(decisions).isEmpty();
    }

    @Test
    void rejectsInvalidThreshold() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        DuplicateDecisionEvaluator.decide(1L, List.of(candidate(2L, 0.9)), 1.01))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("decisionThreshold");
    }

    private static CandidateCustomerResponse candidate(long customerId, double hybridScore) {
        return new CandidateCustomerResponse(
                customerId,
                "nomic-embed-text",
                1.0 - hybridScore,
                hybridScore,
                hybridScore,
                hybridScore,
                hybridScore,
                hybridScore,
                hybridScore,
                DuplicateConfidence.MEDIUM);
    }
}
