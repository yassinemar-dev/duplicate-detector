package com.smartdup.duplicatepersistence;

/**
 * Identity of a customer duplicate relationship, independent of discovery
 * direction. A pair is always stored as {@code (min(id), max(id))}.
 */
public record DuplicatePairKey(long firstCustomerId, long secondCustomerId) {

    public DuplicatePairKey {
        if (firstCustomerId <= 0 || secondCustomerId <= 0) {
            throw new IllegalArgumentException("Customer IDs must be positive");
        }
        if (firstCustomerId >= secondCustomerId) {
            throw new IllegalArgumentException(
                    "Pair key must be strictly ordered: " + firstCustomerId + ", " + secondCustomerId);
        }
    }

    public static DuplicatePairKey of(long firstCustomerId, long secondCustomerId) {
        if (firstCustomerId == secondCustomerId) {
            throw new IllegalArgumentException("Self-pairs are not valid duplicate pairs: " + firstCustomerId);
        }
        long first = Math.min(firstCustomerId, secondCustomerId);
        long second = Math.max(firstCustomerId, secondCustomerId);
        return new DuplicatePairKey(first, second);
    }

    public boolean contains(long customerId) {
        return firstCustomerId == customerId || secondCustomerId == customerId;
    }

    public long other(long customerId) {
        if (customerId == firstCustomerId) {
            return secondCustomerId;
        }
        if (customerId == secondCustomerId) {
            return firstCustomerId;
        }
        throw new IllegalArgumentException("Customer " + customerId + " is not in this pair");
    }

    @Override
    public String toString() {
        return "(" + firstCustomerId + ", " + secondCustomerId + ")";
    }
}
