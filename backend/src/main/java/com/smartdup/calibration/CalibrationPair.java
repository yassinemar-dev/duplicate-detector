package com.smartdup.calibration;

import com.smartdup.entity.Customer;

import java.util.Objects;

/**
 * One labelled pair used for calibration. A positive pair is a known
 * {@code duplicate -> original} relationship from {@code customers.original_id}.
 * Negative pairs are deterministically sampled assumed negatives.
 */
public record CalibrationPair(Customer left, Customer right, boolean positive) {

    public CalibrationPair {
        Objects.requireNonNull(left, "left customer must not be null");
        Objects.requireNonNull(right, "right customer must not be null");
        if (left.getId() == null || right.getId() == null) {
            throw new IllegalArgumentException("calibration customers must be persisted");
        }
        if (left.getId().equals(right.getId())) {
            throw new IllegalArgumentException("self-pairs are not allowed");
        }
    }

    public long leftId() {
        return left.getId();
    }

    public long rightId() {
        return right.getId();
    }

    public String pairKey() {
        return key(leftId(), rightId());
    }

    public static String key(long first, long second) {
        return first < second ? first + ":" + second : second + ":" + first;
    }
}
