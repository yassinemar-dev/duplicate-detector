package com.smartdup.entity;

/**
 * Lifecycle of a candidate duplicate pair. Values match the database
 * {@code duplicate_pairs_status_check} constraint exactly.
 */
public enum DuplicateStatus {
    PENDING,
    CONFIRMED,
    REJECTED,
    SKIPPED
}
