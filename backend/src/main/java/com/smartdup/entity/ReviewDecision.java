package com.smartdup.entity;

/**
 * Human review outcome. Values match the database
 * {@code duplicate_reviews_decision_check} constraint exactly.
 */
public enum ReviewDecision {
    CONFIRMED,
    REJECTED,
    SKIPPED
}
