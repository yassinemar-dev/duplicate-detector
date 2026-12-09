package com.smartdup.externalvalidation;

import com.smartdup.duplicatepersistence.DuplicatePairKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Deterministic, overlap-aware sampler for the 4,250-pair adjudication packet.
 *
 * <p>When a stratum cannot be filled from the frozen candidate surface, the
 * result is marked blocked. No row is invented and no selected pair is silently
 * reassigned to another stratum.</p>
 */
public final class ExternalValidationSampler {

    public static final int REQUIRED_TOTAL = 4250;

    private final FrozenValidationConfig config;

    public ExternalValidationSampler(FrozenValidationConfig config) {
        this.config = config;
    }

    public SamplingResult sample(SnapshotResult snapshot) {
        Map<DuplicatePairKey, SnapshotRow> rowsByKey = new LinkedHashMap<>();
        for (SnapshotRow row : snapshot.rows()) {
            rowsByKey.put(DuplicatePairKey.of(row.canonicalFirstId(), row.canonicalSecondId()), row);
        }

        List<StratumAllocation> allocations = new ArrayList<>();
        Map<String, SnapshotRow> selected = new LinkedHashMap<>();
        Set<DuplicatePairKey> used = new LinkedHashSet<>();

        for (Stratum stratum : Stratum.ordered()) {
            List<Map.Entry<DuplicatePairKey, SnapshotRow>> raw = rowsByKey.entrySet().stream()
                    .filter(entry -> stratum.matches(entry.getValue(),
                            snapshot.hiddenMetadata().get(entry.getKey())))
                    .toList();
            List<Map.Entry<DuplicatePairKey, SnapshotRow>> available = raw.stream()
                    .filter(entry -> !used.contains(entry.getKey()))
                    .toList();
            List<Map.Entry<DuplicatePairKey, SnapshotRow>> ordered = deterministicOrder(stratum, available);
            int allocated = Math.min(stratum.target(), ordered.size());

            List<String> allocatedPairIds = new ArrayList<>();
            for (int index = 0; index < allocated; index++) {
                Map.Entry<DuplicatePairKey, SnapshotRow> entry = ordered.get(index);
                used.add(entry.getKey());
                selected.put(entry.getValue().pairId(), entry.getValue());
                allocatedPairIds.add(entry.getValue().pairId());
            }

            allocations.add(new StratumAllocation(
                    stratum,
                    stratum.target(),
                    raw.size(),
                    available.size(),
                    allocated,
                    stratum.target() - allocated,
                    List.copyOf(allocatedPairIds)));
        }

        List<String> blockers = allocations.stream()
                .filter(allocation -> allocation.shortage() > 0)
                .map(allocation -> String.format("%s: shortage=%d (raw=%d, available_after_reservations=%d, allocated=%d)",
                        allocation.stratum().name(),
                        allocation.shortage(),
                        allocation.rawAvailable(),
                        allocation.availableAfterReservations(),
                        allocation.allocated()))
                .toList();

        boolean blocked = !blockers.isEmpty() || selected.size() != REQUIRED_TOTAL;
        if (!blocked && selected.size() != used.size()) {
            throw new IllegalStateException("canonical pair uniqueness violated");
        }

        return new SamplingResult(
                List.copyOf(allocations),
                Map.copyOf(selected),
                blocked,
                selected.size(),
                REQUIRED_TOTAL,
                blockers);
    }

    private List<Map.Entry<DuplicatePairKey, SnapshotRow>> deterministicOrder(
            Stratum stratum, List<Map.Entry<DuplicatePairKey, SnapshotRow>> available) {
        List<Map.Entry<DuplicatePairKey, SnapshotRow>> ordered = new ArrayList<>(available);
        ordered.sort(Comparator
                .comparingLong((Map.Entry<DuplicatePairKey, SnapshotRow> entry) ->
                        entry.getKey().firstCustomerId())
                .thenComparingLong(entry -> entry.getKey().secondCustomerId()));
        if (stratum == Stratum.RANDOM_CANDIDATES) {
            Collections.shuffle(ordered, new Random(config.samplingSeed()));
        }
        return ordered;
    }

    public enum Stratum {
        KNOWN_POSITIVES(150, 1) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return hidden != null && hidden.syntheticPositive();
            }
        },
        GUARDRAIL_EMAIL(500, 2) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return row.hybridScore() >= 0.70 && row.emailSimilarity() > 0.0;
            }
        },
        CURRENT_RULE_FP_RISK(500, 3) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return row.productionDecision()
                        && row.phoneSimilarity() == 0.0
                        && row.emailSimilarity() == 0.0
                        && row.addressSimilarity() < 0.70;
            }
        },
        NEAR_BOUNDARY_REJECTED(300, 4) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return row.hybridScore() >= 0.65
                        && row.hybridScore() < 0.70
                        && (row.phoneSimilarity() > 0.0
                        || row.emailSimilarity() > 0.0
                        || row.addressSimilarity() >= 0.50);
            }
        },
        GUARDRAIL_PHONE(500, 5) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return row.hybridScore() >= 0.70 && row.phoneSimilarity() > 0.0;
            }
        },
        GUARDRAIL_ADDRESS(500, 6) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return row.hybridScore() >= 0.70 && row.addressSimilarity() >= 0.70;
            }
        },
        ADDRESS_BAND(300, 7) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return row.addressSimilarity() >= 0.50 && row.addressSimilarity() < 0.70;
            }
        },
        SAME_NAME_HIGH_EMBEDDING_NO_EVIDENCE(500, 8) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                boolean sameName = row.nameSimilarity() >= 0.999;
                boolean highEmbeddingNoEvidence = row.embeddingSimilarity() >= 0.90
                        && row.phoneSimilarity() == 0.0
                        && row.emailSimilarity() == 0.0
                        && row.addressSimilarity() < 0.50;
                return sameName || highEmbeddingNoEvidence;
            }
        },
        RANDOM_CANDIDATES(1000, 9) {
            @Override
            boolean matches(SnapshotRow row, HiddenMetadata hidden) {
                return true;
            }
        };

        private final int target;
        private final int priority;

        Stratum(int target, int priority) {
            this.target = target;
            this.priority = priority;
        }

        abstract boolean matches(SnapshotRow row, HiddenMetadata hidden);

        public int target() {
            return target;
        }

        public int priority() {
            return priority;
        }

        public static List<Stratum> ordered() {
            List<Stratum> values = new ArrayList<>(List.of(values()));
            values.sort(Comparator.comparingInt(Stratum::priority));
            return values;
        }
    }

    public record StratumAllocation(
            Stratum stratum,
            int target,
            int rawAvailable,
            int availableAfterReservations,
            int allocated,
            int shortage,
            List<String> pairIds) {
    }

    public record SamplingResult(
            List<StratumAllocation> allocations,
            Map<String, SnapshotRow> selected,
            boolean blocked,
            int totalAllocated,
            int requiredTotal,
            List<String> blockers) {
    }
}
