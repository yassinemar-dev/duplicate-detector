package com.smartdup.service;

import com.smartdup.entity.DuplicateStatus;
import com.smartdup.entity.ReviewDecision;
import com.smartdup.exception.BadRequestException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Explicit duplicate-review status transition rules.
 *
 * <p>Every review decision is allowed from every current status. The decision
 * maps one-to-one onto the pair status, and each submission appends a new
 * {@code duplicate_reviews} row instead of rewriting history:</p>
 *
 * <ul>
 *   <li>PENDING → CONFIRMED, REJECTED, SKIPPED</li>
 *   <li>CONFIRMED → CONFIRMED, REJECTED, SKIPPED (re-review)</li>
 *   <li>REJECTED → CONFIRMED, REJECTED, SKIPPED (re-review)</li>
 *   <li>SKIPPED → CONFIRMED, REJECTED, SKIPPED (re-review)</li>
 * </ul>
 *
 * <p>Re-review never deletes or updates earlier rows; the full history stays
 * available through {@code GET /api/duplicates/{id}/reviews}.</p>
 */
public final class DuplicateReviewPolicy {

    private static final Map<DuplicateStatus, Set<ReviewDecision>> ALLOWED = allowedDecisions();

    private DuplicateReviewPolicy() {
    }

    /**
     * Validates the transition and returns the pair status that must be stored.
     */
    public static DuplicateStatus nextStatus(DuplicateStatus current, ReviewDecision decision) {
        if (decision == null) {
            throw new BadRequestException("decision is required");
        }
        Set<ReviewDecision> allowed = ALLOWED.getOrDefault(current, Set.of());
        if (!allowed.contains(decision)) {
            throw new BadRequestException(
                    "Decision " + decision + " is not allowed from status " + current);
        }
        return switch (decision) {
            case CONFIRMED -> DuplicateStatus.CONFIRMED;
            case REJECTED -> DuplicateStatus.REJECTED;
            case SKIPPED -> DuplicateStatus.SKIPPED;
        };
    }

    private static Map<DuplicateStatus, Set<ReviewDecision>> allowedDecisions() {
        Map<DuplicateStatus, Set<ReviewDecision>> allowed = new EnumMap<>(DuplicateStatus.class);
        for (DuplicateStatus status : DuplicateStatus.values()) {
            allowed.put(status, Set.copyOf(EnumSet.allOf(ReviewDecision.class)));
        }
        return Map.copyOf(allowed);
    }
}
