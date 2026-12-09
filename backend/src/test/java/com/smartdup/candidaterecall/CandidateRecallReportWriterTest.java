package com.smartdup.candidaterecall;

import com.smartdup.dto.DuplicateConfidence;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CandidateRecallReportWriterTest {

    private final CandidateRecallReportWriter writer = new CandidateRecallReportWriter();

    @Test
    void rendersRecallTablesMissedPositivesAndSignoff() {
        String markdown = writer.toMarkdown(result());

        assertThat(markdown).contains("# Phase 6.3 — Candidate Generation Recall Evaluation");
        assertThat(markdown).contains("Phase: 6.3");
        assertThat(markdown).contains("Status: COMPLETE");
        assertThat(markdown).contains("| Configured embedding model | nomic-embed-text |");
        assertThat(markdown).contains("| Known duplicate relationships | 2 |");
        assertThat(markdown).contains("| Flyway version | V6 |");

        assertThat(markdown).contains("## Candidate recall @K (minSimilarity=0.50)");
        assertThat(markdown).contains("| 1 | 2 | 1 | 1 | 0.5000 (50.00%) |");
        assertThat(markdown).contains("| 100 | 2 | 1 | 1 | 0.5000 (50.00%) |");

        assertThat(markdown).contains("## Recall by minSimilarity");
        assertThat(markdown).contains("| 0.50 | 1/2 = 0.5000 (50.00%) | 1/2 = 0.5000 (50.00%) |");
        assertThat(markdown).contains("| 0.70 | 0/2 = 0.0000 (0.00%) | 0/2 = 0.0000 (0.00%) |");

        assertThat(markdown).contains("## Raw pgvector rank distribution");
        assertThat(markdown).contains("## Endpoint/hybrid rank distribution (context only)");
        assertThat(markdown).contains("Count: 1");
        assertThat(markdown).contains("| 4 | 104 | — | — |");

        assertThat(markdown).contains("**Candidate-generation recall (evaluated here):**");
        assertThat(markdown).contains("**Hybrid scoring recall (not evaluated as recall):**");
        assertThat(markdown).contains("**Full-system recall (not evaluated):**");
        assertThat(markdown).contains("Production code behavior changed: NO");
        assertThat(markdown).contains("Phase 6.4 started: NO");
    }

    private static CandidateRecallResult result() {
        CandidateRecallResult.Context context = new CandidateRecallResult.Context(
                "nomic-embed-text", 768, 950, 950, 0, 950, 0, 0, 6);

        List<CandidateRecallResult.TopKRecall> topKs = List.of(
                new CandidateRecallResult.TopKRecall(0.50, 1, 2, 1, 1, 0.5),
                new CandidateRecallResult.TopKRecall(0.50, 5, 2, 1, 1, 0.5),
                new CandidateRecallResult.TopKRecall(0.50, 10, 2, 1, 1, 0.5),
                new CandidateRecallResult.TopKRecall(0.50, 20, 2, 1, 1, 0.5),
                new CandidateRecallResult.TopKRecall(0.50, 50, 2, 1, 1, 0.5),
                new CandidateRecallResult.TopKRecall(0.50, 100, 2, 1, 1, 0.5));

        List<CandidateRecallResult.MinSimilarityRecall> byThreshold = List.of(
                new CandidateRecallResult.MinSimilarityRecall(
                        0.50, topKs.get(2), topKs.get(4)),
                new CandidateRecallResult.MinSimilarityRecall(
                        0.60,
                        new CandidateRecallResult.TopKRecall(0.60, 10, 2, 0, 2, 0.0),
                        new CandidateRecallResult.TopKRecall(0.60, 50, 2, 0, 2, 0.0)),
                new CandidateRecallResult.MinSimilarityRecall(
                        0.70,
                        new CandidateRecallResult.TopKRecall(0.70, 10, 2, 0, 2, 0.0),
                        new CandidateRecallResult.TopKRecall(0.70, 50, 2, 0, 2, 0.0)));

        CandidateRecallResult.PositiveRecall retrieved = new CandidateRecallResult.PositiveRecall(
                3L, 103L, 1, 0.98, 2, 0.92, DuplicateConfidence.HIGH);
        CandidateRecallResult.PositiveRecall missed = new CandidateRecallResult.PositiveRecall(
                4L, 104L, null, null, null, null, null);

        return new CandidateRecallResult(
                context,
                topKs,
                byThreshold,
                List.of(new CandidateRecallResult.RankBucket("1", 1),
                        new CandidateRecallResult.RankBucket("Not retrieved at topK=100", 1)),
                List.of(new CandidateRecallResult.RankBucket("2-5", 1),
                        new CandidateRecallResult.RankBucket("Not in endpoint topK=50", 1)),
                List.of(retrieved, missed),
                List.of(missed));
    }
}
