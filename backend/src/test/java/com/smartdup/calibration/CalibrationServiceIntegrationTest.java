package com.smartdup.calibration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Read-only calibration against the real PostgreSQL development dataset.
 *
 * <p>The test transaction is rolled back. No customer, embedding or duplicate
 * pair is created, updated or deleted, and no Ollama call is made.</p>
 */
@SpringBootTest
@Transactional
class CalibrationServiceIntegrationTest {

    private static final int NEGATIVE_COUNT = 50;
    private static final long SEED = 42L;

    @Autowired
    private CalibrationService calibrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void evaluatesTheActualLabelledDatasetWithoutWriting() {
        int customersBefore = count("customers");
        int embeddingsBefore = count("record_embeddings");
        int duplicatePairsBefore = count("duplicate_pairs");

        CalibrationReport report = calibrationService.evaluate(NEGATIVE_COUNT, SEED);

        assertThat(report.totalCustomers()).isEqualTo(customersBefore);
        assertThat(report.labelledDuplicates()).isEqualTo(150);
        assertThat(report.positivePairs()).isEqualTo(150);
        assertThat(report.negativePairs()).isEqualTo(NEGATIVE_COUNT);
        assertThat(report.seed()).isEqualTo(SEED);
        assertThat(report.embeddingMode()).startsWith("CALIBRATION_PROXY");
        assertThat(report.currentWeightEvaluation().configuration().weights())
                .isEqualTo(new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05));
        assertThat(report.positiveHybridDistribution().count()).isEqualTo(150);
        assertThat(report.negativeHybridDistribution().count()).isEqualTo(NEGATIVE_COUNT);

        assertThat(count("customers")).isEqualTo(customersBefore);
        assertThat(count("record_embeddings")).isEqualTo(embeddingsBefore);
        assertThat(count("duplicate_pairs")).isEqualTo(duplicatePairsBefore);
    }

    @Test
    void sameSeedProducesReproducibleResults() {
        CalibrationReport first = calibrationService.evaluate(NEGATIVE_COUNT, SEED);
        CalibrationReport second = calibrationService.evaluate(NEGATIVE_COUNT, SEED);

        assertThat(second.positiveHybridDistribution()).isEqualTo(first.positiveHybridDistribution());
        assertThat(second.negativeHybridDistribution()).isEqualTo(first.negativeHybridDistribution());
        assertThat(second.bestF1().metrics()).isEqualTo(first.bestF1().metrics());
        assertThat(second.bestWeightEvaluation().configuration().label())
                .isEqualTo(first.bestWeightEvaluation().configuration().label());
    }

    @Test
    void differentSeedChangesTheNegativeSampleButNotThePositives() {
        CalibrationReport first = calibrationService.evaluate(NEGATIVE_COUNT, 42L);
        CalibrationReport second = calibrationService.evaluate(NEGATIVE_COUNT, 7L);

        assertThat(second.positiveHybridDistribution()).isEqualTo(first.positiveHybridDistribution());
        assertThat(second.negativeHybridDistribution()).isNotEqualTo(first.negativeHybridDistribution());
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
        return value == null ? 0 : value;
    }
}
