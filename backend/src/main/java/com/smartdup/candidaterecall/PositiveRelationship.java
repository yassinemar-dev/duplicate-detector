package com.smartdup.candidaterecall;

/**
 * One known duplicate relationship taken from {@code customers.original_id}.
 */
public record PositiveRelationship(long duplicateCustomerId, long originalCustomerId) {
}
