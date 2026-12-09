package com.smartdup.externalvalidation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartdup.duplicatepersistence.DuplicatePairKey;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalValidationPacketWriterTest {

    private static final String[] FORBIDDEN = {
            "original_id", "originalId", "is_seed_duplicate", "seedDuplicate",
            "identity_group", "identityGroup", "production_decision", "productionDecision",
            "guardrail", "confidence", "hybrid_score", "hybridScore"
    };

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final FrozenValidationConfig config = FrozenValidationConfig.production();

    @Test
    void reviewerPacketContainsNoHiddenMetadataOrPredictionLabels() throws IOException {
        Path output = newWriter().write(tempDir.resolve("packet"), readySnapshot(), readySampling(),
                "2026-11-17T00:00:00Z");

        String reviewer = Files.readString(output.resolve("reviewer-template.csv"), StandardCharsets.UTF_8);
        String adjudication = Files.readString(output.resolve("adjudication-template.csv"), StandardCharsets.UTF_8);

        assertThat(reviewer).contains("pair_id", "customer_a_full_name", "reviewer_1_label");
        assertThat(adjudication).contains("adjudicator_label", "adjudicator_rationale");
        assertThat(reviewer.lines().count()).isEqualTo(3);
        assertThat(adjudication.lines().count()).isEqualTo(3);
        for (String forbidden : FORBIDDEN) {
            assertThat(reviewer).doesNotContain(forbidden);
            assertThat(adjudication).doesNotContain(forbidden);
        }
        assertThat(reviewer).contains("Alice Dupont", "Bob Martin");
        assertThat(reviewer).doesNotContain("DUPLICATE", "NOT_DUPLICATE", "UNCERTAIN");
    }

    @Test
    void manifestIsDeterministicAndChecksumIsReproducible() throws IOException {
        Path first = newWriter().write(tempDir.resolve("first"), readySnapshot(), readySampling(),
                "2026-11-17T00:00:00Z");
        Path second = newWriter().write(tempDir.resolve("second"), readySnapshot(), readySampling(),
                "2026-11-17T00:00:00Z");

        String firstManifest = Files.readString(first.resolve("sampling-manifest.json"), StandardCharsets.UTF_8);
        String secondManifest = Files.readString(second.resolve("sampling-manifest.json"), StandardCharsets.UTF_8);

        assertThat(firstManifest).isEqualTo(secondManifest);
        assertThat(firstManifest)
                .contains("\"status\" : \"PACKET_READY_FOR_ADJUDICATION\"")
                .contains("\"totalRows\" : 2")
                .contains("\"requiredTotalRows\" : 4250")
                .contains("\"sourceSnapshotHash\"")
                .contains("\"packetHash\"")
                .contains("\"configurationFingerprint\"")
                .contains("\"generationTimestamp\"");
    }

    @Test
    void blockedPacketHasHeaderOnlyReviewerTemplates() throws IOException {
        ExternalValidationSampler.SamplingResult blocked = new ExternalValidationSampler.SamplingResult(
                List.of(), Map.of(), true, 0, 4250,
                List.of("GUARDRAIL_EMAIL: shortage=500"));

        Path output = newWriter().write(tempDir.resolve("blocked"), readySnapshot(), blocked,
                "2026-11-17T00:00:00Z");

        assertThat(Files.readString(output.resolve("reviewer-template.csv"), StandardCharsets.UTF_8)
                .lines().count()).isEqualTo(1);
        assertThat(Files.readString(output.resolve("adjudication-template.csv"), StandardCharsets.UTF_8)
                .lines().count()).isEqualTo(1);
        assertThat(Files.readString(output.resolve("README.md"), StandardCharsets.UTF_8))
                .contains("PACKET_BLOCKED", "NOT materialized");
    }

    private ExternalValidationPacketWriter newWriter() {
        return new ExternalValidationPacketWriter(objectMapper);
    }

    private SnapshotResult readySnapshot() {
        SnapshotRow first = row("EV-000001", 1, 2, "Alice Dupont", "Bob Martin");
        SnapshotRow second = row("EV-000002", 3, 4, "Carla Durand", "Daoud Benali");
        Map<DuplicatePairKey, HiddenMetadata> hidden = new LinkedHashMap<>();
        hidden.put(DuplicatePairKey.of(1, 2), new HiddenMetadata(true, true, 1L, 1L));
        hidden.put(DuplicatePairKey.of(3, 4), new HiddenMetadata(false, false, null, 3L));
        return new SnapshotResult(config, List.of(first, second), hidden,
                new SnapshotResult.CandidateUniverse(4, 8, 2, 4),
                "source-snapshot-hash", "2026-11-17T00:00:00Z", "git-revision", config.datasetChecksum());
    }

    private ExternalValidationSampler.SamplingResult readySampling() {
        SnapshotResult snapshot = readySnapshot();
        Map<String, SnapshotRow> selected = new LinkedHashMap<>();
        snapshot.rows().forEach(row -> selected.put(row.pairId(), row));
        return new ExternalValidationSampler.SamplingResult(List.of(), selected, false, 2, 4250, List.of());
    }

    private static SnapshotRow row(String pairId, long left, long right, String leftName, String rightName) {
        return new SnapshotRow(
                pairId, left, right, left, right, 1, 0.05, 0.95, 0.90, 0.0, 0.0, 0.80, 0.91,
                "HIGH", true, true, FrozenValidationConfig.EMBEDDING_MODEL, "config", "dataset",
                new CustomerView(left, leftName, left + "@example.test", "0100000001",
                        "1 Street", "Paris"),
                new CustomerView(right, rightName, right + "@example.test", "0100000002",
                        "2 Street", "Paris"));
    }
}
