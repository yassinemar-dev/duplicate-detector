package com.smartdup.calibration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Read-only Phase 6.2 evaluation against the 950 stored production embeddings.
 *
 * <p>The test transaction is rolled back. No Ollama call is made, no embedding
 * is regenerated, and no customer or duplicate table is written.</p>
 */
@SpringBootTest
@Transactional
class RealEmbeddingCalibrationServiceIntegrationTest {

    private static final int NEGATIVE_COUNT = 50;
    private static final long SEED = 42L;

    @Autowired
    private RealEmbeddingCalibrationService calibrationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void evaluatesRealStoredEmbeddingsWithoutWriting() {
        int customersBefore = count("customers");
        int embeddingsBefore = count("record_embeddings");
        int pairsBefore = count("duplicate_pairs");
        int reviewsBefore = count("duplicate_reviews");

        RealCalibrationResult result = calibrationService.evaluate(NEGATIVE_COUNT, SEED);
        CalibrationReport report = result.report();

        assertThat(customersBefore).isEqualTo(950);
        assertThat(embeddingsBefore).isEqualTo(950);
        assertThat(report.embeddingMode()).startsWith("REAL_PRODUCTION_EMBEDDINGS");
        assertThat(report.embeddingMode()).contains("nomic-embed-text");
        assertThat(report.embeddingMode()).doesNotContain("CALIBRATION_PROXY (");
        assertThat(report.totalCustomers()).isEqualTo(customersBefore);
        assertThat(report.positivePairs()).isEqualTo(150);
        assertThat(report.negativePairs()).isEqualTo(NEGATIVE_COUNT);
        assertThat(report.seed()).isEqualTo(SEED);
        assertThat(report.currentWeightEvaluation().configuration().weights())
                .isEqualTo(new CalibrationWeights(0.60, 0.15, 0.10, 0.10, 0.05));
        assertThat(report.bestF1().metrics().f1()).isBetween(0.0, 1.0);

        assertThat(result.coverage().model()).isEqualTo("nomic-embed-text");
        assertThat(result.coverage().expectedDimensions()).isEqualTo(768);
        assertThat(result.coverage().customers()).isEqualTo(950);
        assertThat(result.coverage().customersWithActiveProductionEmbedding()).isEqualTo(950);
        assertThat(result.coverage().customersMissingActiveProductionEmbedding()).isZero();
        assertThat(result.coverage().duplicateActiveCustomers()).isZero();
        assertThat(result.coverage().wrongModelRows()).isZero();
        assertThat(result.coverage().wrongDimensionRows()).isZero();
        assertThat(result.coverage().invalidVectorRows()).isZero();
        assertThat(result.coverage().invalidHashRows()).isZero();
        assertThat(result.coverage().complete()).isTrue();

        assertThat(result.positiveConfidence().total()).isEqualTo(report.positivePairs());
        assertThat(result.negativeConfidence().total()).isEqualTo(report.negativePairs());
        assertThat(result.highThreshold()).isEqualTo(0.85);
        assertThat(result.mediumThreshold()).isEqualTo(0.70);

        assertThat(count("customers")).isEqualTo(customersBefore);
        assertThat(count("record_embeddings")).isEqualTo(embeddingsBefore);
        assertThat(count("duplicate_pairs")).isEqualTo(pairsBefore);
        assertThat(count("duplicate_reviews")).isEqualTo(reviewsBefore);
    }

    @Test
    void sameSeedProducesReproducibleRealEmbeddingResults() {
        RealCalibrationResult first = calibrationService.evaluate(NEGATIVE_COUNT, SEED);
        RealCalibrationResult second = calibrationService.evaluate(NEGATIVE_COUNT, SEED);

        assertThat(second.report().positiveHybridDistribution())
                .isEqualTo(first.report().positiveHybridDistribution());
        assertThat(second.report().negativeHybridDistribution())
                .isEqualTo(first.report().negativeHybridDistribution());
        assertThat(second.report().bestF1().metrics()).isEqualTo(first.report().bestF1().metrics());
        assertThat(second.positiveConfidence()).isEqualTo(first.positiveConfidence());
        assertThat(second.negativeConfidence()).isEqualTo(first.negativeConfidence());
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
        return value == null ? 0 : value;
    }
}
