package com.smartdup.candidaterecall;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.repository.CandidateMatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure aggregation logic for Phase 6.3. It computes recall from repository
 * results; it never reads a database, calls Ollama, or writes any table.
 */
public final class CandidateRecallEvaluator {

    public static final double BASE_MIN_SIMILARITY = 0.50;
    public static final List<Integer> TOP_K_VALUES = List.of(1, 5, 10, 20, 50, 100);
    public static final List<Double> MIN_SIMILARITY_VALUES = List.of(0.50, 0.60, 0.70);

    private static final List<String> EMBEDDING_RANK_BUCKETS = List.of(
            "1", "2-5", "6-10", "11-20", "21-50", "51-100", "Not retrieved at topK=100");
    private static final List<String> ENDPOINT_RANK_BUCKETS = List.of(
            "1", "2-5", "6-10", "11-20", "21-50", "Not in endpoint topK=50");

    private CandidateRecallEvaluator() {
    }

    public static CandidateRecallResult evaluate(
            CandidateRecallResult.Context context,
            List<PositiveRelationship> positives,
            Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> candidateMatches,
            Map<Long, List<CandidateCustomerResponse>> endpointResults) {

        Objects.requireNonNull(context, "context must not be null");
        Objects.requireNonNull(positives, "positives must not be null");
        Objects.requireNonNull(candidateMatches, "candidateMatches must not be null");
        Objects.requireNonNull(endpointResults, "endpointResults must not be null");

        List<CandidateRecallResult.TopKRecall> topKRecalls = new ArrayList<>();
        for (int topK : TOP_K_VALUES) {
            topKRecalls.add(recallAt(BASE_MIN_SIMILARITY, topK, positives, candidateMatches));
        }

        List<CandidateRecallResult.MinSimilarityRecall> minSimilarityRecalls = new ArrayList<>();
        for (double minSimilarity : MIN_SIMILARITY_VALUES) {
            minSimilarityRecalls.add(new CandidateRecallResult.MinSimilarityRecall(
                    minSimilarity,
                    recallAt(minSimilarity, 10, positives, candidateMatches),
                    recallAt(minSimilarity, 50, positives, candidateMatches)));
        }

        Map<Long, List<CandidateMatch>> baseTop100 =
                requiredMatches(candidateMatches, new CandidateRecallQueryKey(BASE_MIN_SIMILARITY, 100));
        Map<Long, Integer> embeddingRanks = new HashMap<>();
        Map<Long, Double> embeddingSimilarities = new HashMap<>();
        for (PositiveRelationship positive : positives) {
            List<CandidateMatch> matches = baseTop100.get(positive.duplicateCustomerId());
            if (matches == null) {
                throw new IllegalArgumentException(
                        "No topK=100 candidate matches for duplicate customer "
                                + positive.duplicateCustomerId());
            }
            for (int index = 0; index < matches.size(); index++) {
                CandidateMatch match = matches.get(index);
                if (match.customerId() == positive.originalCustomerId()) {
                    embeddingRanks.put(positive.duplicateCustomerId(), index + 1);
                    embeddingSimilarities.put(positive.duplicateCustomerId(), match.similarity());
                    break;
                }
            }
        }

        List<CandidateRecallResult.PositiveRecall> positiveRecalls = new ArrayList<>();
        for (PositiveRelationship positive : positives) {
            List<CandidateCustomerResponse> endpoint = endpointResults.get(positive.duplicateCustomerId());
            if (endpoint == null) {
                throw new IllegalArgumentException(
                        "No endpoint result for duplicate customer " + positive.duplicateCustomerId());
            }

            Integer endpointRank = null;
            Double hybridScore = null;
            com.smartdup.dto.DuplicateConfidence confidence = null;
            for (int index = 0; index < endpoint.size(); index++) {
                CandidateCustomerResponse response = endpoint.get(index);
                if (response.customerId() == positive.originalCustomerId()) {
                    endpointRank = index + 1;
                    hybridScore = response.hybridScore();
                    confidence = response.confidence();
                    break;
                }
            }

            positiveRecalls.add(new CandidateRecallResult.PositiveRecall(
                    positive.duplicateCustomerId(),
                    positive.originalCustomerId(),
                    embeddingRanks.get(positive.duplicateCustomerId()),
                    embeddingSimilarities.get(positive.duplicateCustomerId()),
                    endpointRank,
                    hybridScore,
                    confidence));
        }

        List<String> embeddingBuckets = positiveRecalls.stream()
                .map(CandidateRecallResult.PositiveRecall::embeddingRank)
                .map(CandidateRecallEvaluator::embeddingRankBucket)
                .toList();
        List<String> endpointBuckets = positiveRecalls.stream()
                .map(CandidateRecallResult.PositiveRecall::endpointRank)
                .map(CandidateRecallEvaluator::endpointRankBucket)
                .toList();

        List<CandidateRecallResult.PositiveRecall> missed = positiveRecalls.stream()
                .filter(recall -> recall.embeddingRank() == null)
                .toList();

        return new CandidateRecallResult(
                context,
                topKRecalls,
                minSimilarityRecalls,
                countBuckets(EMBEDDING_RANK_BUCKETS, embeddingBuckets),
                countBuckets(ENDPOINT_RANK_BUCKETS, endpointBuckets),
                positiveRecalls,
                missed);
    }

    private static CandidateRecallResult.TopKRecall recallAt(
            double minSimilarity,
            int topK,
            List<PositiveRelationship> positives,
            Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> candidateMatches) {

        Map<Long, List<CandidateMatch>> bySource =
                requiredMatches(candidateMatches, new CandidateRecallQueryKey(minSimilarity, topK));

        int retrieved = 0;
        for (PositiveRelationship positive : positives) {
            List<CandidateMatch> matches = bySource.get(positive.duplicateCustomerId());
            if (matches == null) {
                throw new IllegalArgumentException(
                        "No candidate matches for duplicate customer "
                                + positive.duplicateCustomerId() + " at minSimilarity="
                                + minSimilarity + ", topK=" + topK);
            }
            boolean found = matches.stream()
                    .anyMatch(match -> match.customerId() == positive.originalCustomerId());
            if (found) {
                retrieved++;
            }
        }

        int missed = positives.size() - retrieved;
        double recall = positives.isEmpty() ? 0.0 : (double) retrieved / positives.size();
        return new CandidateRecallResult.TopKRecall(
                minSimilarity, topK, positives.size(), retrieved, missed, recall);
    }

    private static Map<Long, List<CandidateMatch>> requiredMatches(
            Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> candidateMatches,
            CandidateRecallQueryKey key) {

        Map<Long, List<CandidateMatch>> matches = candidateMatches.get(key);
        if (matches == null) {
            throw new IllegalArgumentException("No candidate matches for query " + key);
        }
        return matches;
    }

    private static String embeddingRankBucket(Integer rank) {
        if (rank == null || rank > 100) {
            return "Not retrieved at topK=100";
        }
        if (rank == 1) {
            return "1";
        }
        if (rank <= 5) {
            return "2-5";
        }
        if (rank <= 10) {
            return "6-10";
        }
        if (rank <= 20) {
            return "11-20";
        }
        if (rank <= 50) {
            return "21-50";
        }
        return "51-100";
    }

    private static String endpointRankBucket(Integer rank) {
        if (rank == null || rank > 50) {
            return "Not in endpoint topK=50";
        }
        if (rank == 1) {
            return "1";
        }
        if (rank <= 5) {
            return "2-5";
        }
        if (rank <= 10) {
            return "6-10";
        }
        if (rank <= 20) {
            return "11-20";
        }
        return "21-50";
    }

    private static List<CandidateRecallResult.RankBucket> countBuckets(
            List<String> labels, List<String> observed) {

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String label : labels) {
            counts.put(label, 0);
        }
        for (String bucket : observed) {
            counts.merge(bucket, 1, Integer::sum);
        }
        return labels.stream()
                .map(label -> new CandidateRecallResult.RankBucket(label, counts.get(label)))
                .toList();
    }
}
