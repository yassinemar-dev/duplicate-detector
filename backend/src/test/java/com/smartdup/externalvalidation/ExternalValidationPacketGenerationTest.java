package com.smartdup.externalvalidation;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/** Read-only production-data generation of the Phase 6.4.3 validation artifacts. */
@SpringBootTest
@Transactional
class ExternalValidationPacketGenerationTest {

    @Autowired
    private ExternalValidationSnapshotService snapshotService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void generatesBlockedPacketWithoutChangingProductionData() throws IOException {
        int customersBefore = count("customers");
        int embeddingsBefore = count("record_embeddings");
        int pairsBefore = count("duplicate_pairs");
        int reviewsBefore = count("duplicate_reviews");

        SnapshotResult snapshot = snapshotService.buildSnapshot();
        assertThat(snapshot.universe().sourceCustomers()).isEqualTo(950);
        assertThat(snapshot.universe().rawCandidateRows()).isEqualTo(47_500);
        assertThat(snapshot.universe().canonicalPairs()).isEqualTo(32_817);
        assertThat(snapshot.datasetChecksum()).isEqualTo(FrozenValidationConfig.DATASET_CHECKSUM);
        assertThat(snapshot.rows()).hasSize(32_817);

        ExternalValidationSampler.SamplingResult sampling =
                new ExternalValidationSampler(snapshot.config()).sample(snapshot);
        assertThat(sampling.blocked()).isTrue();
        assertThat(sampling.totalAllocated()).isEqualTo(2_103);
        assertAllocation(sampling, ExternalValidationSampler.Stratum.KNOWN_POSITIVES, 150, 150, 150, 150, 0);
        assertAllocation(sampling, ExternalValidationSampler.Stratum.GUARDRAIL_EMAIL, 500, 0, 0, 0, 500);
        assertAllocation(sampling, ExternalValidationSampler.Stratum.CURRENT_RULE_FP_RISK,
                500, 66, 59, 59, 441);
        assertAllocation(sampling, ExternalValidationSampler.Stratum.NEAR_BOUNDARY_REJECTED,
                300, 104, 94, 94, 206);
        assertAllocation(sampling, ExternalValidationSampler.Stratum.GUARDRAIL_PHONE,
                500, 114, 0, 0, 500);
        assertAllocation(sampling, ExternalValidationSampler.Stratum.GUARDRAIL_ADDRESS,
                500, 110, 0, 0, 500);

        Path output = new ExternalValidationPacketWriter(new ObjectMapper()).write(
                Path.of("..", "docs", "external-validation"),
                snapshot,
                sampling,
                OffsetDateTime.now(ZoneOffset.UTC).toString());

        String reviewer = Files.readString(output.resolve("reviewer-template.csv"), StandardCharsets.UTF_8);
        assertThat(reviewer.lines().count()).isEqualTo(1);
        assertThat(reviewer).doesNotContain(
                "original_id", "originalId", "is_seed_duplicate", "seedDuplicate",
                "production_decision", "productionDecision", "guardrail", "confidence",
                "hybrid_score", "hybridScore", "DUPLICATE", "NOT_DUPLICATE", "UNCERTAIN");

        String manifest = Files.readString(output.resolve("sampling-manifest.json"), StandardCharsets.UTF_8);
        assertThat(manifest).contains("\"status\" : \"PACKET_BLOCKED\"");
        assertThat(manifest).contains("\"totalRows\" : 2103");
        assertThat(manifest).contains("\"requiredTotalRows\" : 4250");

        assertThat(count("customers")).isEqualTo(customersBefore).isEqualTo(950);
        assertThat(count("record_embeddings")).isEqualTo(embeddingsBefore).isEqualTo(950);
        assertThat(count("duplicate_pairs")).isEqualTo(pairsBefore).isZero();
        assertThat(count("duplicate_reviews")).isEqualTo(reviewsBefore).isZero();
    }

    private static void assertAllocation(ExternalValidationSampler.SamplingResult result,
                                         ExternalValidationSampler.Stratum stratum,
                                         int target,
                                         int raw,
                                         int available,
                                         int allocated,
                                         int shortage) {
        ExternalValidationSampler.StratumAllocation actual = result.allocations().stream()
                .filter(allocation -> allocation.stratum() == stratum)
                .findFirst()
                .orElseThrow();
        assertThat(actual.target()).isEqualTo(target);
        assertThat(actual.rawAvailable()).isEqualTo(raw);
        assertThat(actual.availableAfterReservations()).isEqualTo(available);
        assertThat(actual.allocated()).isEqualTo(allocated);
        assertThat(actual.shortage()).isEqualTo(shortage);
    }

    private int count(String table) {
        Integer value = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
        return value == null ? 0 : value;
    }
}
