package com.smartdup.externalvalidation;

import com.smartdup.duplicatepersistence.DuplicatePairKey;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalValidationSamplerTest {

    private final FrozenValidationConfig config = FrozenValidationConfig.production();

    @Test
    void samplesExactTargetCountsDeterministicallyWithUniqueCanonicalPairs() {
        SnapshotResult snapshot = sufficientSnapshot();
        ExternalValidationSampler sampler = new ExternalValidationSampler(config);

        ExternalValidationSampler.SamplingResult first = sampler.sample(snapshot);
        ExternalValidationSampler.SamplingResult second = sampler.sample(snapshot);

        assertThat(first.blocked()).isFalse();
        assertThat(first.totalAllocated()).isEqualTo(ExternalValidationSampler.REQUIRED_TOTAL);
        assertThat(first.allocations()).allSatisfy(allocation ->
                assertThat(allocation.shortage()).isZero());
        assertThat(first.selected()).hasSize(4250);
        assertThat(first.selected().values()).extracting(SnapshotRow::canonicalFirstId)
                .isNotNull();

        Map<String, Long> canonicalKeys = new LinkedHashMap<>();
        for (SnapshotRow row : first.selected().values()) {
            String key = row.canonicalFirstId() + ":" + row.canonicalSecondId();
            canonicalKeys.put(key, canonicalKeys.getOrDefault(key, 0L) + 1);
        }
        assertThat(canonicalKeys).hasSize(4250);
        assertThat(canonicalKeys.values()).allMatch(count -> count == 1);

        assertThat(second.selected().keySet()).isEqualTo(first.selected().keySet());
        assertThat(second.allocations().stream().map(ExternalValidationSampler.StratumAllocation::pairIds).toList())
                .isEqualTo(first.allocations().stream().map(ExternalValidationSampler.StratumAllocation::pairIds).toList());
    }

    @Test
    void reportsBlockedStrataWithoutInventingRows() {
        List<SnapshotRow> rows = new ArrayList<>();
        Map<DuplicatePairKey, HiddenMetadata> hidden = new LinkedHashMap<>();
        addRow(rows, hidden, true, 0.90, 0.90, 0.0, 0.5, 0.0, 0.8, 0.10, false);
        addRow(rows, hidden, false, 0.90, 0.20, 0.0, 0.0, 0.0, 0.6, 0.75, true);
        addRow(rows, hidden, false, 0.90, 0.20, 0.0, 0.0, 0.0, 0.6, 0.75, true);

        SnapshotResult snapshot = new SnapshotResult(config, rows, hidden,
                new SnapshotResult.CandidateUniverse(10, 30, rows.size(), 10),
                "hash", "timestamp", "revision", config.datasetChecksum());

        ExternalValidationSampler.SamplingResult result = new ExternalValidationSampler(config).sample(snapshot);

        assertThat(result.blocked()).isTrue();
        assertThat(result.allocations()).extracting(ExternalValidationSampler.StratumAllocation::stratum)
                .contains(ExternalValidationSampler.Stratum.GUARDRAIL_EMAIL,
                        ExternalValidationSampler.Stratum.CURRENT_RULE_FP_RISK);
        ExternalValidationSampler.StratumAllocation email = allocation(result,
                ExternalValidationSampler.Stratum.GUARDRAIL_EMAIL);
        assertThat(email.rawAvailable()).isZero();
        assertThat(email.allocated()).isZero();
        assertThat(email.shortage()).isEqualTo(500);
        ExternalValidationSampler.StratumAllocation fpRisk = allocation(result,
                ExternalValidationSampler.Stratum.CURRENT_RULE_FP_RISK);
        assertThat(fpRisk.rawAvailable()).isEqualTo(2);
        assertThat(fpRisk.allocated()).isEqualTo(2);
        assertThat(fpRisk.shortage()).isEqualTo(498);
        assertThat(result.blockers()).anyMatch(blocker -> blocker.contains("GUARDRAIL_EMAIL"));
    }

    private static ExternalValidationSampler.StratumAllocation allocation(
            ExternalValidationSampler.SamplingResult result,
            ExternalValidationSampler.Stratum stratum) {
        return result.allocations().stream()
                .filter(candidate -> candidate.stratum() == stratum)
                .findFirst()
                .orElseThrow();
    }

    private SnapshotResult sufficientSnapshot() {
        List<SnapshotRow> rows = new ArrayList<>();
        Map<DuplicatePairKey, HiddenMetadata> hidden = new LinkedHashMap<>();

        for (int i = 0; i < 150; i++) {
            addRow(rows, hidden, true, 0.99, 1.0, 0.0, 0.5, 0.0, 0.8, 0.90, false);
        }
        for (int i = 0; i < 500; i++) {
            addRow(rows, hidden, false, 0.90, 0.10, 1.0, 0.0, 0.0, 0.1, 0.80, false);
        }
        for (int i = 0; i < 500; i++) {
            addRow(rows, hidden, false, 0.90, 0.10, 0.0, 0.0, 0.0, 0.6, 0.75, true);
        }
        for (int i = 0; i < 300; i++) {
            addRow(rows, hidden, false, 0.90, 0.10, 0.0, 0.0, 0.0, 0.55, 0.67, false);
        }
        for (int i = 0; i < 500; i++) {
            addRow(rows, hidden, false, 0.90, 0.20, 0.0, 0.6, 0.0, 0.1, 0.80, false);
        }
        for (int i = 0; i < 500; i++) {
            addRow(rows, hidden, false, 0.90, 0.20, 0.0, 0.0, 0.0, 0.8, 0.80, false);
        }
        for (int i = 0; i < 300; i++) {
            addRow(rows, hidden, false, 0.80, 0.20, 0.0, 0.0, 0.0, 0.6, 0.60, false);
        }
        for (int i = 0; i < 500; i++) {
            addRow(rows, hidden, false, 0.95, 1.0, 0.0, 0.0, 0.0, 0.1, 0.60, false);
        }
        for (int i = 0; i < 1000; i++) {
            addRow(rows, hidden, false, 0.50, 0.10, 0.0, 0.0, 0.0, 0.1, 0.30, false);
        }

        return new SnapshotResult(config, rows, hidden,
                new SnapshotResult.CandidateUniverse(4000, 40000, rows.size(), 4000),
                "snapshot-hash", "timestamp", "revision", config.datasetChecksum());
    }

    private static void addRow(List<SnapshotRow> rows,
                               Map<DuplicatePairKey, HiddenMetadata> hidden,
                               boolean positive,
                               double embedding,
                               double name,
                               double email,
                               double phone,
                               double addressBand,
                               double address,
                               double hybrid,
                               boolean fpRisk) {
        int pairNumber = rows.size() + 1;
        long left = pairNumber * 10L;
        long right = left + 5L;
        DuplicatePairKey key = DuplicatePairKey.of(left, right);
        boolean productionDecision = hybrid >= 0.70;
        boolean guardrail = productionDecision && (phone > 0 || email > 0 || address >= 0.70);
        if (fpRisk && !(productionDecision && phone == 0 && email == 0 && address < 0.70)) {
            throw new IllegalStateException("test row does not match FP-risk band");
        }
        rows.add(new SnapshotRow(
                String.format(Locale.ROOT, "EV-%06d", pairNumber),
                left,
                right,
                key.firstCustomerId(),
                key.secondCustomerId(),
                1,
                0.05,
                embedding,
                name,
                email,
                phone,
                address,
                hybrid,
                "MEDIUM",
                productionDecision,
                guardrail,
                configModel(),
                "config",
                "dataset",
                new CustomerView(left, "Name A", "a@example.test", "0100000001", "1 Street A", "Paris"),
                new CustomerView(right, "Name B", "b@example.test", "0100000002", "2 Street B", "Paris")));
        hidden.put(key, new HiddenMetadata(positive, positive,
                positive ? left : null, left));
    }

    private static String configModel() {
        return FrozenValidationConfig.EMBEDDING_MODEL;
    }
}
