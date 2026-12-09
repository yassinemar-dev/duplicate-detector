package com.smartdup.candidaterecall;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.repository.CandidateMatch;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CandidateRecallEvaluatorTest {

    private static final double BASE = 0.50;

    private static final List<PositiveRelationship> POSITIVES = List.of(
            new PositiveRelationship(1L, 101L),
            new PositiveRelationship(2L, 102L),
            new PositiveRelationship(3L, 103L),
            new PositiveRelationship(4L, 104L));

    @Test
    void computesRecallRankBucketsAndMissedPositives() {
        Map<Long, Integer> baseRanks = Map.of(1L, 1, 2L, 3, 3L, 12, 4L, 999);
        Map<Long, Integer> higherThresholdRanks = Map.of(1L, 1, 2L, 999, 3L, 12, 4L, 999);
        Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> matches =
                candidateMatches(baseRanks, higherThresholdRanks);
        Map<Long, List<CandidateCustomerResponse>> endpoint = endpointResults(
                Map.of(1L, 1, 2L, 5, 3L, 2, 4L, 999));

        CandidateRecallResult result = CandidateRecallEvaluator.evaluate(
                context(), POSITIVES, matches, endpoint);

        assertThat(result.topKRecalls()).hasSize(6);
        assertThat(recallAt(result, 1).retrieved()).isEqualTo(1);
        assertThat(recallAt(result, 5).retrieved()).isEqualTo(2);
        assertThat(recallAt(result, 10).retrieved()).isEqualTo(2);
        assertThat(recallAt(result, 20).retrieved()).isEqualTo(3);
        assertThat(recallAt(result, 50).retrieved()).isEqualTo(3);
        assertThat(recallAt(result, 100).retrieved()).isEqualTo(3);
        assertThat(recallAt(result, 100).missed()).isEqualTo(1);
        assertThat(recallAt(result, 100).recall()).isEqualTo(0.75);

        assertThat(minRecall(result, 0.50).atTop10().retrieved()).isEqualTo(2);
        assertThat(minRecall(result, 0.50).atTop50().retrieved()).isEqualTo(3);
        assertThat(minRecall(result, 0.70).atTop10().retrieved()).isEqualTo(1);
        assertThat(minRecall(result, 0.70).atTop50().retrieved()).isEqualTo(2);

        assertThat(bucket(result.embeddingRankBuckets(), "1")).isEqualTo(1);
        assertThat(bucket(result.embeddingRankBuckets(), "2-5")).isEqualTo(1);
        assertThat(bucket(result.embeddingRankBuckets(), "6-10")).isZero();
        assertThat(bucket(result.embeddingRankBuckets(), "11-20")).isEqualTo(1);
        assertThat(bucket(result.embeddingRankBuckets(), "Not retrieved at topK=100")).isEqualTo(1);

        assertThat(bucket(result.endpointRankBuckets(), "1")).isEqualTo(1);
        assertThat(bucket(result.endpointRankBuckets(), "2-5")).isEqualTo(2);
        assertThat(bucket(result.endpointRankBuckets(), "Not in endpoint topK=50")).isEqualTo(1);

        assertThat(result.missedAtTop100()).hasSize(1);
        assertThat(result.missedAtTop100().get(0).duplicateCustomerId()).isEqualTo(4L);
        assertThat(result.missedAtTop100().get(0).originalCustomerId()).isEqualTo(104L);
        assertThat(result.missedAtTop100().get(0).embeddingRank()).isNull();

        CandidateRecallResult.PositiveRecall third = result.positives().get(2);
        assertThat(third.embeddingRank()).isEqualTo(12);
        assertThat(third.embeddingSimilarity()).isNotNull();
        assertThat(third.endpointRank()).isEqualTo(2);
        assertThat(third.confidence()).isEqualTo(DuplicateConfidence.HIGH);
    }

    @Test
    void rejectsIncompleteEvaluationInput() {
        Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> matches = candidateMatches(
                Map.of(1L, 1, 2L, 2, 3L, 3, 4L, 4),
                Map.of(1L, 1, 2L, 2, 3L, 3, 4L, 4));
        matches.remove(new CandidateRecallQueryKey(BASE, 100));
        Map<Long, List<CandidateCustomerResponse>> endpoint = endpointResults(
                Map.of(1L, 1, 2L, 2, 3L, 3, 4L, 4));

        assertThatThrownBy(() -> CandidateRecallEvaluator.evaluate(
                context(), POSITIVES, matches, endpoint))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("topK=100");
    }

    private static CandidateRecallResult.Context context() {
        return new CandidateRecallResult.Context(
                "nomic-embed-text", 768, 10, 10, 0, 10, 0, 0, 6);
    }

    private static CandidateRecallResult.TopKRecall recallAt(CandidateRecallResult result, int topK) {
        return result.topKRecalls().stream()
                .filter(recall -> recall.topK() == topK)
                .findFirst()
                .orElseThrow();
    }

    private static CandidateRecallResult.MinSimilarityRecall minRecall(
            CandidateRecallResult result, double minSimilarity) {
        return result.minSimilarityRecalls().stream()
                .filter(recall -> Double.compare(recall.minSimilarity(), minSimilarity) == 0)
                .findFirst()
                .orElseThrow();
    }

    private static int bucket(List<CandidateRecallResult.RankBucket> buckets, String label) {
        return buckets.stream()
                .filter(bucket -> bucket.label().equals(label))
                .findFirst()
                .orElseThrow()
                .count();
    }

    private static Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> candidateMatches(
            Map<Long, Integer> baseRanks, Map<Long, Integer> higherThresholdRanks) {

        Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> all = new LinkedHashMap<>();
        for (int topK : CandidateRecallEvaluator.TOP_K_VALUES) {
            all.put(new CandidateRecallQueryKey(BASE, topK), matchesFor(POSITIVES, baseRanks, topK));
        }
        for (double minSimilarity : List.of(0.60, 0.70)) {
            all.put(new CandidateRecallQueryKey(minSimilarity, 10),
                    matchesFor(POSITIVES, higherThresholdRanks, 10));
            all.put(new CandidateRecallQueryKey(minSimilarity, 50),
                    matchesFor(POSITIVES, higherThresholdRanks, 50));
        }
        all.put(new CandidateRecallQueryKey(BASE, 10), matchesFor(POSITIVES, baseRanks, 10));
        all.put(new CandidateRecallQueryKey(BASE, 50), matchesFor(POSITIVES, baseRanks, 50));
        return all;
    }

    private static Map<Long, List<CandidateMatch>> matchesFor(
            List<PositiveRelationship> positives, Map<Long, Integer> ranks, int topK) {

        Map<Long, List<CandidateMatch>> bySource = new HashMap<>();
        for (PositiveRelationship positive : positives) {
            int rank = ranks.get(positive.duplicateCustomerId());
            int size = Math.min(rank, topK);
            List<CandidateMatch> matches = new ArrayList<>();
            for (int position = 1; position <= size; position++) {
                boolean expected = position == rank;
                long customerId = expected
                        ? positive.originalCustomerId()
                        : 9_000 + positive.duplicateCustomerId() * 100 + position;
                matches.add(new CandidateMatch(
                        customerId, 0.99 - position * 0.001, position * 0.001, "nomic-embed-text"));
            }
            bySource.put(positive.duplicateCustomerId(), matches);
        }
        return bySource;
    }

    private static Map<Long, List<CandidateCustomerResponse>> endpointResults(
            Map<Long, Integer> ranks) {

        Map<Long, List<CandidateCustomerResponse>> bySource = new HashMap<>();
        for (PositiveRelationship positive : POSITIVES) {
            int rank = ranks.get(positive.duplicateCustomerId());
            int size = Math.min(rank, 50);
            List<CandidateCustomerResponse> responses = new ArrayList<>();
            for (int position = 1; position <= size; position++) {
                boolean expected = position == rank;
                long customerId = expected
                        ? positive.originalCustomerId()
                        : 8_000 + positive.duplicateCustomerId() * 100 + position;
                responses.add(new CandidateCustomerResponse(
                        customerId,
                        "nomic-embed-text",
                        position * 0.001,
                        1.0 - position * 0.001,
                        0.9, 0.9, 0.9, 0.9,
                        expected ? 0.91 : 0.10,
                        expected ? DuplicateConfidence.HIGH : DuplicateConfidence.LOW));
            }
            bySource.put(positive.duplicateCustomerId(), responses);
        }
        return bySource;
    }
}
