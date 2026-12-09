package com.smartdup.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Append-only human review history for a duplicate pair.
 */
@Entity
@Table(name = "duplicate_reviews")
public class DuplicateReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "duplicate_pair_id", nullable = false)
    private Long duplicatePairId;

    @Column(name = "reviewer", nullable = false, length = 120)
    private String reviewer;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false, length = 20)
    private ReviewDecision decision;

    @Column(name = "comment", columnDefinition = "text")
    private String comment;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected DuplicateReview() {
        // Required by JPA.
    }

    public DuplicateReview(Long duplicatePairId,
                           String reviewer,
                           ReviewDecision decision,
                           String comment) {
        this.duplicatePairId = duplicatePairId;
        this.reviewer = reviewer;
        this.decision = decision;
        this.comment = comment;
    }

    public Long getId() {
        return id;
    }

    public Long getDuplicatePairId() {
        return duplicatePairId;
    }

    public String getReviewer() {
        return reviewer;
    }

    public ReviewDecision getDecision() {
        return decision;
    }

    public String getComment() {
        return comment;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DuplicateReview that)) {
            return false;
        }
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
