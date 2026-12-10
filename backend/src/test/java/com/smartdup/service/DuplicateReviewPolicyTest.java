package com.smartdup.service;

import com.smartdup.entity.DuplicateStatus;
import com.smartdup.entity.ReviewDecision;
import com.smartdup.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DuplicateReviewPolicyTest {

    @ParameterizedTest
    @EnumSource(DuplicateStatus.class)
    void everyDecisionIsAllowedFromEveryStatus(DuplicateStatus current) {
        assertThat(DuplicateReviewPolicy.nextStatus(current, ReviewDecision.CONFIRMED))
                .isEqualTo(DuplicateStatus.CONFIRMED);
        assertThat(DuplicateReviewPolicy.nextStatus(current, ReviewDecision.REJECTED))
                .isEqualTo(DuplicateStatus.REJECTED);
        assertThat(DuplicateReviewPolicy.nextStatus(current, ReviewDecision.SKIPPED))
                .isEqualTo(DuplicateStatus.SKIPPED);
    }

    @Test
    void pendingCanBeResolved() {
        assertThat(DuplicateReviewPolicy.nextStatus(DuplicateStatus.PENDING, ReviewDecision.CONFIRMED))
                .isEqualTo(DuplicateStatus.CONFIRMED);
        assertThat(DuplicateReviewPolicy.nextStatus(DuplicateStatus.PENDING, ReviewDecision.REJECTED))
                .isEqualTo(DuplicateStatus.REJECTED);
    }

    @Test
    void skippedPairCanBeResolved() {
        assertThat(DuplicateReviewPolicy.nextStatus(DuplicateStatus.SKIPPED, ReviewDecision.CONFIRMED))
                .isEqualTo(DuplicateStatus.CONFIRMED);
        assertThat(DuplicateReviewPolicy.nextStatus(DuplicateStatus.SKIPPED, ReviewDecision.REJECTED))
                .isEqualTo(DuplicateStatus.REJECTED);
    }

    @Test
    void confirmedAndRejectedPairsCanBeReReviewed() {
        assertThat(DuplicateReviewPolicy.nextStatus(DuplicateStatus.CONFIRMED, ReviewDecision.REJECTED))
                .isEqualTo(DuplicateStatus.REJECTED);
        assertThat(DuplicateReviewPolicy.nextStatus(DuplicateStatus.REJECTED, ReviewDecision.CONFIRMED))
                .isEqualTo(DuplicateStatus.CONFIRMED);
    }

    @Test
    void rejectsMissingDecision() {
        assertThatThrownBy(() ->
                DuplicateReviewPolicy.nextStatus(DuplicateStatus.PENDING, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("decision is required");
    }
}
