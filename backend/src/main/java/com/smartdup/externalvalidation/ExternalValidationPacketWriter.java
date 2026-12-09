package com.smartdup.externalvalidation;

import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Writes validation artifacts only. Never writes to production database tables. */
public final class ExternalValidationPacketWriter {

    public static final String PACKET_READY = "PACKET_READY_FOR_ADJUDICATION";
    public static final String PACKET_BLOCKED = "PACKET_BLOCKED";

    private static final String REVIEWER_HEADER = String.join(",",
            "pair_id",
            "customer_a_full_name", "customer_a_email", "customer_a_phone",
            "customer_a_address", "customer_a_city",
            "customer_b_full_name", "customer_b_email", "customer_b_phone",
            "customer_b_address", "customer_b_city",
            "reviewer_1_label", "reviewer_1_rationale",
            "reviewer_2_label", "reviewer_2_rationale");

    private static final String ADJUDICATION_HEADER = String.join(",",
            "pair_id",
            "reviewer_1_label", "reviewer_1_rationale",
            "reviewer_2_label", "reviewer_2_rationale",
            "adjudicator_label", "adjudicator_rationale");

    private final ObjectMapper objectMapper;

    public ExternalValidationPacketWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public Path write(Path outputDirectory,
                      SnapshotResult snapshot,
                      ExternalValidationSampler.SamplingResult sampling,
                      String generationTimestamp) throws IOException {
        Files.createDirectories(outputDirectory);
        String status = sampling.blocked() ? PACKET_BLOCKED : PACKET_READY;
        String packetHash = packetHash(snapshot, sampling);

        writeProtocol(outputDirectory.resolve("protocol.md"));
        Files.writeString(outputDirectory.resolve("README.md"), readme(status, sampling), StandardCharsets.UTF_8);
        Files.writeString(outputDirectory.resolve("reviewer-template.csv"),
                reviewerCsv(sampling), StandardCharsets.UTF_8);
        Files.writeString(outputDirectory.resolve("adjudication-template.csv"),
                adjudicationCsv(sampling), StandardCharsets.UTF_8);
        objectMapper.writer(new DefaultPrettyPrinter()).writeValue(
                outputDirectory.resolve("internal-snapshot-summary.json").toFile(),
                snapshotSummary(snapshot));
        objectMapper.writer(new DefaultPrettyPrinter()).writeValue(
                outputDirectory.resolve("sampling-manifest.json").toFile(),
                manifest(snapshot, sampling, status, packetHash, generationTimestamp));
        return outputDirectory;
    }

    private Map<String, Object> manifest(SnapshotResult snapshot,
                                         ExternalValidationSampler.SamplingResult sampling,
                                         String status,
                                         String packetHash,
                                         String generationTimestamp) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("status", status);
        root.put("packetVersion", snapshot.config().packetVersion());
        root.put("protocolVersion", snapshot.config().protocolVersion());
        root.put("samplingSeed", snapshot.config().samplingSeed());
        root.put("sourceSnapshotHash", snapshot.snapshotHash());
        root.put("packetHash", packetHash);
        root.put("totalRows", sampling.totalAllocated());
        root.put("requiredTotalRows", sampling.requiredTotal());
        root.put("configurationFingerprint", snapshot.config().configurationFingerprint());
        root.put("generationTimestamp", generationTimestamp);
        root.put("softwareRevision", snapshot.softwareRevision());
        root.put("datasetChecksum", snapshot.datasetChecksum());
        root.put("blocked", sampling.blocked());
        root.put("blockers", sampling.blockers());
        root.put("candidateUniverse", Map.of(
                "sourceCustomers", snapshot.universe().sourceCustomers(),
                "rawCandidateRows", snapshot.universe().rawCandidateRows(),
                "canonicalPairs", snapshot.universe().canonicalPairs(),
                "activeEmbeddings", snapshot.universe().activeEmbeddings()));

        List<Map<String, Object>> strata = new ArrayList<>();
        for (ExternalValidationSampler.StratumAllocation allocation : sampling.allocations()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("stratum", allocation.stratum().name());
            row.put("priority", allocation.stratum().priority());
            row.put("target", allocation.target());
            row.put("rawAvailable", allocation.rawAvailable());
            row.put("availableAfterReservations", allocation.availableAfterReservations());
            row.put("allocated", allocation.allocated());
            row.put("shortage", allocation.shortage());
            strata.add(row);
        }
        root.put("strata", strata);
        return root;
    }

    private Map<String, Object> snapshotSummary(SnapshotResult snapshot) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("snapshotHash", snapshot.snapshotHash());
        root.put("snapshotTimestamp", snapshot.snapshotTimestamp());
        root.put("datasetChecksum", snapshot.datasetChecksum());
        root.put("configurationFingerprint", snapshot.config().configurationFingerprint());
        root.put("canonicalPairs", snapshot.rows().size());
        root.put("hiddenMetadataExported", false);
        root.put("hiddenFields", List.of(
                "original_id", "is_seed_duplicate", "identity_group_id"));
        return root;
    }

    private String reviewerCsv(ExternalValidationSampler.SamplingResult sampling) {
        StringBuilder out = new StringBuilder(REVIEWER_HEADER).append('\n');
        if (!sampling.blocked()) {
            sampling.selected().values().stream()
                    .sorted(Comparator.comparing(SnapshotRow::pairId))
                    .forEach(row -> {
                        CustomerView left = row.source();
                        CustomerView right = row.candidate();
                        out.append(csv(row.pairId())).append(',')
                                .append(csv(left.fullName())).append(',')
                                .append(csv(left.email())).append(',')
                                .append(csv(left.phone())).append(',')
                                .append(csv(left.address())).append(',')
                                .append(csv(left.city())).append(',')
                                .append(csv(right.fullName())).append(',')
                                .append(csv(right.email())).append(',')
                                .append(csv(right.phone())).append(',')
                                .append(csv(right.address())).append(',')
                                .append(csv(right.city())).append(',')
                                .append(",,,,,\n");
                    });
        }
        return out.toString();
    }

    private String adjudicationCsv(ExternalValidationSampler.SamplingResult sampling) {
        StringBuilder out = new StringBuilder(ADJUDICATION_HEADER).append('\n');
        if (!sampling.blocked()) {
            sampling.selected().values().stream()
                    .sorted(Comparator.comparing(SnapshotRow::pairId))
                    .forEach(row -> out.append(csv(row.pairId())).append(",,,,,,\n"));
        }
        return out.toString();
    }

    private String readme(String status, ExternalValidationSampler.SamplingResult sampling) {
        StringBuilder out = new StringBuilder();
        out.append("# External validation packet\n\n");
        out.append("Status: `").append(status).append("`\n\n");
        out.append("This directory is an analysis-only validation artifact. No duplicate pair was persisted, ");
        out.append("no label was assigned, and production configuration was not changed.\n\n");
        if (sampling.blocked()) {
            out.append("## Blockers\n\n");
            sampling.blockers().forEach(blocker -> out.append("- ").append(blocker).append('\n'));
            out.append("\nThe 4,250-pair packet was NOT materialized. Reviewer templates contain headers only.\n");
        } else {
            out.append("The 4,250-pair packet is ready for blinded adjudication.\n");
        }
        out.append("\nAccess restriction: reviewers receive only `reviewer-template.csv` and\n");
        out.append("`adjudication-template.csv`. `sampling-manifest.json` and\n");
        out.append("`internal-snapshot-summary.json` are internal-only and contain no row-level\n");
        out.append("hidden-label mapping.\n\n");
        out.append("Artifacts:\n\n");
        out.append("- `protocol.md` — frozen review protocol\n");
        out.append("- `sampling-manifest.json` — deterministic sampling and checksums\n");
        out.append("- `reviewer-template.csv` — blinded reviewer worksheet\n");
        out.append("- `adjudication-template.csv` — adjudicator worksheet\n");
        out.append("- `internal-snapshot-summary.json` — non-sensitive snapshot summary\n");
        return out.toString();
    }

    private void writeProtocol(Path destination) throws IOException {
        Path source = Path.of("..", "docs", "external-validation-protocol.md");
        if (Files.exists(source)) {
            Files.writeString(destination, Files.readString(source), StandardCharsets.UTF_8);
            return;
        }
        Files.writeString(destination,
                "# External validation protocol\n\nProtocol source document is not available in this working directory.\n",
                StandardCharsets.UTF_8);
    }

    private String packetHash(SnapshotResult snapshot,
                              ExternalValidationSampler.SamplingResult sampling) {
        StringBuilder material = new StringBuilder();
        material.append(snapshot.config().configurationFingerprint()).append('|');
        material.append(snapshot.snapshotHash()).append('|');
        material.append(sampling.requiredTotal()).append('|');
        material.append(sampling.totalAllocated()).append('|');
        material.append(sampling.blocked()).append('|');
        sampling.allocations().forEach(allocation -> material.append(String.format(Locale.ROOT,
                        "%s:%d:%d:%d:%d;",
                        allocation.stratum().name(),
                        allocation.target(),
                        allocation.rawAvailable(),
                        allocation.availableAfterReservations(),
                        allocation.allocated())));
        sampling.selected().keySet().stream().sorted().forEach(pairId -> material.append(pairId).append(';'));
        return Sha256.hash(material.toString());
    }

    private static String csv(String value) {
        String safe = value == null ? "" : value;
        boolean quote = safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r");
        String escaped = safe.replace("\"", "\"\"");
        return quote ? "\"" + escaped + "\"" : escaped;
    }
}
