package com.smartdup.duplicatepersistence;

/** Database-level integrity snapshot for duplicate_pairs. */
public record DatabaseIntegrity(
        long totalPairs,
        long totalCustomerPairs,
        long distinctUnorderedCustomerPairs,
        long selfPairs,
        long reversedDuplicates,
        long invalidCustomerIds,
        long invalidScores,
        long nonPendingPairs,
        long duplicateReviews) {

    public boolean clean() {
        return reversedDuplicates == 0
                && selfPairs == 0
                && invalidCustomerIds == 0
                && invalidScores == 0;
    }
}
