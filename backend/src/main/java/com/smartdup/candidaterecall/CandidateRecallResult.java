package com.smartdup.candidaterecall;

import com.smartdup.dto.DuplicateConfidence;

import java.util.List;
import java.util.Objects;

/**
 * Complete Phase 6.3 evaluation result.
 *
 * <p>All lists are immutable snapshots so the report writer and tests cannot
 * accidentally change an evaluation after it has been produced.</p>
 */
public record CandidateRecallResult(
        Context context,
        List<TopKRecall> topKRecalls,
        List<MinSimilarityRecall> minSimilarityRecalls,
        List<RankBucket> embeddingRankBuckets,
        List<RankBucket> endpointRankBuckets,
        List<PositiveRecall> positives,
        List<PositiveRecall> missedAtTop100) {

    public CandidateRecallResult {
        Objects.requireNonNull(context, "context must not be null");
        topKRecalls = List.copyOf(topKRecalls);
        minSimilarityRecalls = List.copyOf(minSimilarityRecalls);
        embeddingRankBuckets = List.copyOf(embeddingRankBuckets);
        endpointRankBuckets = List.copyOf(endpointRankBuckets);
        positives = List.copyOf(positives);
        missedAtTop100 = List.copyOf(missedAtTop100);
    }

    public record Context(
            String model,
            int dimensions,
            long totalCustomers,
            long activeEmbeddings,
            long missingEmbeddings,
            long totalEmbeddingRows,
            long duplicatePairs,
            long duplicateReviews,
            int flywayVersion) {
    }

    public record TopKRecall(
            double minSimilarity,
            int topK,
            int positives,
            int retrieved,
            int missed,
            double recall) {
    }

    public record MinSimilarityRecall(
            double minSimilarity,
            TopKRecall atTop10,
            TopKRecall atTop50) {
    }

    public record RankBucket(String label, int count) {
    }

    public record PositiveRecall(
            long duplicateCustomerId,
            long originalCustomerId,
            Integer embeddingRank,
            Double embeddingSimilarity,
            Integer endpointRank,
            Double hybridScore,
            DuplicateConfidence confidence) {
    }
}
