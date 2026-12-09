package com.smartdup.duplicatepersistence;

import java.util.List;
import java.util.Objects;

/** Complete Phase 6.4 dry-run or persistence execution result. */
public record DuplicatePersistenceResult(
        Mode mode,
        DuplicateDecisionResult.Config config,
        DatabaseContext database,
        int evaluatedCustomers,
        List<QualifyingDuplicatePair> qualifyingPairs,
        ValidationResult validation,
        DatabaseIntegrity integrity,
        int skippedExistingPairs,
        int persistedPairs) {

    public DuplicatePersistenceResult {
        Objects.requireNonNull(mode, "mode must not be null");
        qualifyingPairs = List.copyOf(qualifyingPairs);
    }

    public enum Mode {
        DRY_RUN,
        PERSIST
    }

    public record DatabaseContext(
            long customers,
            long activeEmbeddings,
            long missingEmbeddings,
            long totalEmbeddingRows,
            long duplicatePairs,
            long duplicateReviews,
            int flywayVersion) {
    }
}
