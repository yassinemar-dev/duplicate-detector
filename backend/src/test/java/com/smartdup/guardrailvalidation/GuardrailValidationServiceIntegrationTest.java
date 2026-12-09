package com.smartdup.guardrailvalidation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Read-only integration validation against the stored production embeddings.
 * The test transaction is rolled back; no persistence workflow is invoked.
 */
@SpringBootTest
@Transactional
class GuardrailValidationServiceIntegrationTest {

    @Autowired
    private GuardrailValidationService validationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void reproducesCandidateUniverseMetricsWithoutWriting() {
        int customersBefore = count("customers");
        int embeddingsBefore = count("record_embeddings");
        int pairsBefore = count("duplicate_pairs");
        int reviewsBefore = count("duplicate_reviews");

        GuardrailValidationResult result = validationService.validate();

        assertThat(result.embeddingCoverage().complete()).isTrue();
        assertThat(result.candidateUniverse().sourceCustomers()).isEqualTo(950);
        assertThat(result.candidateUniverse().rawCandidateRows()).isEqualTo(47_500);
        assertThat(result.candidateUniverse().canonicalPairs()).isEqualTo(32_817);
        assertThat(result.candidateUniverse().labelledPositives()).isEqualTo(150);
        assertThat(result.candidateUniverse().labelledPositivesPresent()).isEqualTo(150);

        assertMetrics(result.currentRule().metrics(), 136, 59, 14, 32_608);
        assertMetrics(result.proposedGuardrail().metrics(), 129, 0, 21, 32_667);
        assertMetrics(result.higherThreshold().metrics(), 95, 0, 55, 32_667);

        assertThat(result.addressSweep()).hasSize(6);
        assertThat(result.ablations()).hasSize(6);
        assertThat(result.seedEvaluations()).hasSize(5);
        assertThat(result.seedEvaluations()).allSatisfy(seed -> {
            assertThat(seed.positives()).isEqualTo(150);
            assertThat(seed.negatives()).isEqualTo(300);
            assertThat(seed.guardrail().metrics().falsePositives()).isZero();
        });
        assertThat(result.seedStability().minFalsePositives()).isZero();
        assertThat(result.seedStability().maxFalsePositives()).isZero();
        assertThat(result.edgeCases()).hasSize(6);

        assertThat(count("customers")).isEqualTo(customersBefore);
        assertThat(count("record_embeddings")).isEqualTo(embeddingsBefore);
        assertThat(count("duplicate_pairs")).isEqualTo(pairsBefore);
        assertThat(count("duplicate_reviews")).isEqualTo(reviewsBefore);
        assertThat(count("duplicate_pairs")).isZero();
        assertThat(count("duplicate_reviews")).isZero();
    }

    private static void assertMetrics(GuardrailMetrics metrics,
                                      long tp, long fp, long fn, long tn) {
        assertThat(metrics.truePositives()).isEqualTo(tp);
        assertThat(metrics.falsePositives()).isEqualTo(fp);
        assertThat(metrics.falseNegatives()).isEqualTo(fn);
        assertThat(metrics.trueNegatives()).isEqualTo(tn);
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
        return value == null ? 0 : value;
    }
}
