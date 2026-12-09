package com.smartdup.externalvalidation;

import com.smartdup.duplicatepersistence.DuplicatePairKey;

import java.util.List;
import java.util.Map;

/** Result of a read-only candidate snapshot generation run. */
public record SnapshotResult(
        FrozenValidationConfig config,
        List<SnapshotRow> rows,
        Map<DuplicatePairKey, HiddenMetadata> hiddenMetadata,
        CandidateUniverse universe,
        String snapshotHash,
        String snapshotTimestamp,
        String softwareRevision,
        String datasetChecksum) {

    public record CandidateUniverse(
            int sourceCustomers,
            int rawCandidateRows,
            int canonicalPairs,
            int activeEmbeddings) {
    }
}
