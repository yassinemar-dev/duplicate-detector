package com.smartdup.candidaterecall;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Renders the Phase 6.3 candidate-generation recall report.
 */
@Component
public class CandidateRecallReportWriter {

    public String toMarkdown(CandidateRecallResult result) {
        CandidateRecallResult.Context context = result.context();
        StringBuilder out = new StringBuilder(8_192);

        out.append("# Phase 6.3 — Candidate Generation Recall Evaluation\n\n");
        out.append("Phase: 6.3  \n");
        out.append("Status: COMPLETE  \n");
        out.append("Evaluation type: candidate-generation recall only\n\n");

        out.append("## Evaluation setup\n\n");
        out.append("| Check | Value |\n| --- | ---: |\n");
        out.append("| Configured embedding model | ").append(context.model()).append(" |\n");
        out.append("| Expected dimensions | ").append(context.dimensions()).append(" |\n");
        out.append("| Total customers | ").append(context.totalCustomers()).append(" |\n");
        out.append("| Customers with active production embedding | ")
                .append(context.activeEmbeddings()).append(" |\n");
        out.append("| Customers missing active production embedding | ")
                .append(context.missingEmbeddings()).append(" |\n");
        out.append("| Total embedding rows | ").append(context.totalEmbeddingRows()).append(" |\n");
        out.append("| Known duplicate relationships | ").append(result.positives().size()).append(" |\n");
        out.append("| duplicate_pairs | ").append(context.duplicatePairs()).append(" |\n");
        out.append("| duplicate_reviews | ").append(context.duplicateReviews()).append(" |\n");
        out.append("| Flyway version | V").append(context.flywayVersion()).append(" |\n\n");

        out.append("- Ground truth: all ")
                .append(result.positives().size())
                .append(" customers with a non-null `original_id`, joined to an existing original customer.\n");
        out.append("- For each duplicate customer, the expected candidate is its known original customer.\n");
        out.append("- Candidate generation uses the existing pgvector "
                + "`CandidateEmbeddingRepository.findSimilarCustomers(...)` query with the configured model, "
                + "active-only filter, `minSimilarity` and `topK`.\n");
        out.append("- Real stored embeddings were used. No Ollama call was made, no embedding was generated or "
                + "changed, and no database table was written.\n");
        out.append("- topK=100 was passed directly to the existing repository in evaluation-only code because "
                + "the public endpoint intentionally caps topK at 50.\n");
        out.append("- The endpoint/hybrid rank table below is context only; it does not define candidate-generation "
                + "recall.\n\n");

        appendTopKTable(out, result);
        appendMinSimilarityTable(out, result);
        appendEmbeddingRankTable(out, result);
        appendEndpointRankTable(out, result);
        appendMissedTable(out, result);
        appendRecallBoundaries(out);
        appendInterpretation(out, result);
        appendLimitations(out);
        appendRecommendation(out);
        appendSignoff(out);

        return out.toString();
    }

    private static void appendTopKTable(StringBuilder out, CandidateRecallResult result) {
        out.append("## Candidate recall @K (minSimilarity=0.50)\n\n");
        out.append("| topK | Positives | Retrieved | Missed | Recall |\n");
        out.append("| ---: | ---: | ---: | ---: | ---: |\n");
        for (CandidateRecallResult.TopKRecall recall : result.topKRecalls()) {
            out.append("| ").append(recall.topK())
                    .append(" | ").append(recall.positives())
                    .append(" | ").append(recall.retrieved())
                    .append(" | ").append(recall.missed())
                    .append(" | ").append(percent(recall.recall())).append(" |\n");
        }
        out.append('\n');
    }

    private static void appendMinSimilarityTable(StringBuilder out, CandidateRecallResult result) {
        out.append("## Recall by minSimilarity\n\n");
        out.append("| minSimilarity | recall@10 | recall@50 |\n");
        out.append("| ---: | ---: | ---: |\n");
        for (CandidateRecallResult.MinSimilarityRecall recall : result.minSimilarityRecalls()) {
            out.append("| ").append(fmt(recall.minSimilarity()))
                    .append(" | ").append(countAndPercent(recall.atTop10()))
                    .append(" | ").append(countAndPercent(recall.atTop50()))
                    .append(" |\n");
        }
        out.append('\n');
        out.append("A higher `minSimilarity` can only remove candidates from the producing set, so recall is not "
                + "expected to increase when this filter is raised.\n\n");
    }

    private static void appendEmbeddingRankTable(StringBuilder out, CandidateRecallResult result) {
        out.append("## Raw pgvector rank distribution\n\n");
        out.append("At topK=100 and minSimilarity=0.50, rank is the 1-based position of the known original in the "
                + "pgvector embedding-similarity ordering, before hybrid scoring.\n\n");
        appendRankTable(out, "pgvector rank", result.embeddingRankBuckets(), result.positives().size());
    }

    private static void appendEndpointRankTable(StringBuilder out, CandidateRecallResult result) {
        out.append("## Endpoint/hybrid rank distribution (context only)\n\n");
        out.append("At minSimilarity=0.50, the existing `CandidateRetrievalService` was called with its maximum "
                + "topK of 50. This shows how hybrid scoring reorders the same candidate set; it is not a "
                + "hybrid-scoring recall or full-system recall result.\n\n");
        appendRankTable(out, "endpoint rank", result.endpointRankBuckets(), result.positives().size());
    }

    private static void appendRankTable(StringBuilder out,
                                        String label,
                                        List<CandidateRecallResult.RankBucket> buckets,
                                        int total) {
        out.append("| ").append(label).append(" | Known originals | Share |\n");
        out.append("| --- | ---: | ---: |\n");
        for (CandidateRecallResult.RankBucket bucket : buckets) {
            out.append("| ").append(bucket.label())
                    .append(" | ").append(bucket.count())
                    .append(" | ").append(percent(total == 0 ? 0.0 : (double) bucket.count() / total))
                    .append(" |\n");
        }
        out.append('\n');
    }

    private static void appendMissedTable(StringBuilder out, CandidateRecallResult result) {
        out.append("## Positives missed at topK=100\n\n");
        out.append("Count: ").append(result.missedAtTop100().size()).append("\n\n");
        if (result.missedAtTop100().isEmpty()) {
            out.append("None. Every known original was present in the pgvector topK=100 candidate set at "
                    + "minSimilarity=0.50.\n\n");
            return;
        }

        out.append("| Duplicate customer | Expected original | pgvector rank | Endpoint rank |\n");
        out.append("| ---: | ---: | --- | --- |\n");
        for (CandidateRecallResult.PositiveRecall recall : result.missedAtTop100()) {
            out.append("| ").append(recall.duplicateCustomerId())
                    .append(" | ").append(recall.originalCustomerId())
                    .append(" | ").append(rankOrDash(recall.embeddingRank()))
                    .append(" | ").append(rankOrDash(recall.endpointRank()))
                    .append(" |\n");
        }
        out.append('\n');
    }

    private static void appendRecallBoundaries(StringBuilder out) {
        out.append("## Recall type boundaries\n\n");
        out.append("- **Candidate-generation recall (evaluated here):** fraction of the 150 known originals "
                + "returned by the pgvector candidate query for their duplicate customer at a given "
                + "`minSimilarity` and `topK`.\n");
        out.append("- **Hybrid scoring recall (not evaluated as recall):** the endpoint reorders the candidate "
                + "set by hybrid score, but this phase applies no duplicate classification threshold and "
                + "persists no pairs. Endpoint ranks above are positional context only.\n");
        out.append("- **Full-system recall (not evaluated):** would require candidate generation, hybrid "
                + "classification, duplicate-pair persistence, review outcome and merge behavior together. "
                + "Pair-level candidate availability does not imply full-system recall.\n\n");
    }

    private static void appendInterpretation(StringBuilder out, CandidateRecallResult result) {
        CandidateRecallResult.TopKRecall at10 = find(result.topKRecalls(), 10);
        CandidateRecallResult.TopKRecall at50 = find(result.topKRecalls(), 50);
        CandidateRecallResult.TopKRecall at100 = find(result.topKRecalls(), 100);
        CandidateRecallResult.MinSimilarityRecall baseThreshold = find(result.minSimilarityRecalls(), 0.50);
        CandidateRecallResult.MinSimilarityRecall highThreshold = find(result.minSimilarityRecalls(), 0.70);

        out.append("## Interpretation\n\n");
        out.append("- At topK=10 / minSimilarity=0.50, candidate generation retrieved ")
                .append(at10.retrieved()).append("/").append(at10.positives())
                .append(" known originals (").append(percent(at10.recall())).append(").\n");
        out.append("- At topK=50 / minSimilarity=0.50, candidate generation retrieved ")
                .append(at50.retrieved()).append("/").append(at50.positives())
                .append(" known originals (").append(percent(at50.recall())).append(").\n");
        out.append("- At topK=100 / minSimilarity=0.50, candidate generation retrieved ")
                .append(at100.retrieved()).append("/").append(at100.positives())
                .append(" known originals (").append(percent(at100.recall()))
                .append("), leaving ").append(at100.missed()).append(" missed positives.\n");
        out.append("- Raising minSimilarity from 0.50 to 0.70 changed recall@10 from ")
                .append(countAndPercent(baseThreshold.atTop10())).append(" to ")
                .append(countAndPercent(highThreshold.atTop10()))
                .append(" and recall@50 from ")
                .append(countAndPercent(baseThreshold.atTop50())).append(" to ")
                .append(countAndPercent(highThreshold.atTop50())).append(".\n");
        out.append("- Candidate generation is sufficient for a pair only when the known original is present in "
                + "the selected topK. This result establishes candidate-set availability, not final duplicate "
                + "detection.\n");
        if (at100.missed() > 0) {
            out.append("- The ").append(at100.missed())
                    .append(" positives missed at topK=100 cannot be recovered by hybrid scoring or review "
                            + "while the current query and threshold remain in use.\n");
        } else {
            out.append("- No positive was missed at topK=100 at minSimilarity=0.50.\n");
        }
        out.append('\n');
    }

    private static void appendLimitations(StringBuilder out) {
        out.append("## Identified limitations and bottleneck\n\n");
        out.append("- The pgvector stage ranks by embedding similarity only. Strong name, email, phone or address "
                + "signals cannot rescue a known original that is absent from the candidate set.\n");
        out.append("- The public endpoint caps topK at 50. topK=100 was evaluated only by calling the existing "
                + "repository directly; the cap and defaults were not changed.\n");
        out.append("- This evaluation uses the known `original_id` relationships and assumes they are the "
                + "ground truth for candidate availability.\n");
        out.append("- No duplicate classification threshold, persistence decision, review workflow or merge "
                + "outcome was exercised here.\n\n");
    }

    private static void appendRecommendation(StringBuilder out) {
        out.append("## Recommendation for the next phase\n\n");
        out.append("- Do not optimize candidate retrieval, change weights, thresholds, topK defaults, the model, "
                + "dimensions or embeddings from this report alone.\n");
        out.append("- Use these candidate-generation recall numbers as an input to Phase 6.4 planning only.\n");
        out.append("- If any future phase needs positives beyond the current candidate set, treat that as a "
                + "separately approved retrieval investigation rather than an incidental change here.\n\n");
    }

    private static void appendSignoff(StringBuilder out) {
        out.append("## Phase 6.3 sign-off\n\n");
        out.append("Phase: 6.3  \n");
        out.append("Status: COMPLETE  \n");
        out.append("Real embeddings used: YES  \n");
        out.append("Candidate-generation recall evaluated: YES  \n");
        out.append("Production code behavior changed: NO  \n");
        out.append("Production configuration changed: NO  \n");
        out.append("Embeddings modified: NO  \n");
        out.append("duplicate_pairs persisted: NO  \n");
        out.append("duplicate_reviews persisted: NO  \n");
        out.append("Flyway changed: NO  \n");
        out.append("Phase 6.4 started: NO\n");
    }

    private static CandidateRecallResult.TopKRecall find(
            List<CandidateRecallResult.TopKRecall> recalls, int topK) {
        return recalls.stream()
                .filter(recall -> recall.topK() == topK
                        && Double.compare(recall.minSimilarity(), 0.50) == 0)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No recall result for topK=" + topK));
    }

    private static CandidateRecallResult.MinSimilarityRecall find(
            List<CandidateRecallResult.MinSimilarityRecall> recalls, double minSimilarity) {
        return recalls.stream()
                .filter(recall -> Double.compare(recall.minSimilarity(), minSimilarity) == 0)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "No recall result for minSimilarity=" + minSimilarity));
    }

    private static String countAndPercent(CandidateRecallResult.TopKRecall recall) {
        return recall.retrieved() + "/" + recall.positives()
                + " = " + percent(recall.recall());
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.4f (%.2f%%)", value, value * 100.0);
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String rankOrDash(Integer rank) {
        return rank == null ? "—" : String.valueOf(rank);
    }
}
