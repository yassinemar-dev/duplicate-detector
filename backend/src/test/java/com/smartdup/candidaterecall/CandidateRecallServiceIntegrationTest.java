package com.smartdup.candidaterecall;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Read-only Phase 6.3 evaluation against the real stored production embeddings.
 *
 * <p>The test transaction is rolled back. No Ollama call is made, no embedding
 * is regenerated, and no customer, embedding or duplicate row is written.</p>
 */
@SpringBootTest
@Transactional
class CandidateRecallServiceIntegrationTest {

    @Autowired
    private CandidateRecallService evaluationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void evaluatesAllKnownDuplicatesWithoutWriting() {
        int customersBefore = count("customers");
        int embeddingsBefore = count("record_embeddings");
        int pairsBefore = count("duplicate_pairs");
        int reviewsBefore = count("duplicate_reviews");

        CandidateRecallResult result = evaluationService.evaluate();

        assertThat(result.positives()).hasSize(150);
        assertThat(result.context().model()).isEqualTo("nomic-embed-text");
        assertThat(result.context().dimensions()).isEqualTo(768);
        assertThat(result.context().totalCustomers()).isEqualTo(customersBefore);
        assertThat(result.context().activeEmbeddings()).isEqualTo(950);
        assertThat(result.context().missingEmbeddings()).isZero();
        assertThat(result.context().flywayVersion()).isEqualTo(6);
        // Phase 6.4 may have persisted pairs; this read-only evaluation must
        // observe the current count without changing it.
        assertThat(result.context().duplicatePairs()).isEqualTo(pairsBefore);
        assertThat(result.context().duplicateReviews()).isEqualTo(reviewsBefore);

        assertThat(result.topKRecalls()).hasSize(6);
        assertThat(result.topKRecalls()).extracting(CandidateRecallResult.TopKRecall::topK)
                .containsExactly(1, 5, 10, 20, 50, 100);
        for (int index = 1; index < result.topKRecalls().size(); index++) {
            assertThat(result.topKRecalls().get(index).retrieved())
                    .isGreaterThanOrEqualTo(result.topKRecalls().get(index - 1).retrieved());
        }

        CandidateRecallResult.TopKRecall at100 = result.topKRecalls().get(5);
        assertThat(at100.retrieved() + result.missedAtTop100().size()).isEqualTo(150);
        assertThat(result.embeddingRankBuckets()).extracting(CandidateRecallResult.RankBucket::count)
                .doesNotContain(-1);

        assertThat(result.minSimilarityRecalls()).hasSize(3);
        assertThat(result.minSimilarityRecalls())
                .extracting(CandidateRecallResult.MinSimilarityRecall::minSimilarity)
                .containsExactly(0.50, 0.60, 0.70);
        for (int index = 1; index < result.minSimilarityRecalls().size(); index++) {
            CandidateRecallResult.MinSimilarityRecall previous = result.minSimilarityRecalls().get(index - 1);
            CandidateRecallResult.MinSimilarityRecall current = result.minSimilarityRecalls().get(index);
            assertThat(current.atTop10().retrieved()).isLessThanOrEqualTo(previous.atTop10().retrieved());
            assertThat(current.atTop50().retrieved()).isLessThanOrEqualTo(previous.atTop50().retrieved());
        }

        String markdown = new CandidateRecallReportWriter().toMarkdown(result);
        assertThat(markdown).contains("Candidate-generation recall evaluated: YES");
        assertThat(markdown).contains("Phase 6.4 started: NO");

        assertThat(count("customers")).isEqualTo(customersBefore);
        assertThat(count("record_embeddings")).isEqualTo(embeddingsBefore);
        assertThat(count("duplicate_pairs")).isEqualTo(pairsBefore);
        assertThat(count("duplicate_reviews")).isEqualTo(reviewsBefore);
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
        return value == null ? 0 : value;
    }
}
