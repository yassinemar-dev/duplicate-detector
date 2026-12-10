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
 * A candidate duplicate pair. A pair is either a customer pair or a product
 * pair; the database checks that exactly one pair type is populated and that
 * A-B / B-A duplicates cannot both exist.
 */
@Entity
@Table(name = "duplicate_pairs")
public class DuplicatePair {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_a_id")
    private Long customerAId;

    @Column(name = "customer_b_id")
    private Long customerBId;

    @Column(name = "product_a_id")
    private Long productAId;

    @Column(name = "product_b_id")
    private Long productBId;

    @Column(name = "similarity", nullable = false)
    private double similarity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private DuplicateStatus status = DuplicateStatus.PENDING;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime updatedAt;

    protected DuplicatePair() {
        // Required by JPA.
    }

    public DuplicatePair(Long customerAId,
                         Long customerBId,
                         Long productAId,
                         Long productBId,
                         double similarity,
                         DuplicateStatus status) {
        this.customerAId = customerAId;
        this.customerBId = customerBId;
        this.productAId = productAId;
        this.productBId = productBId;
        this.similarity = similarity;
        this.status = status == null ? DuplicateStatus.PENDING : status;
    }

    /**
     * Applies a reviewed status. The caller must persist the entity in the same
     * transaction as the corresponding {@code duplicate_reviews} insert.
     */
    public void changeStatus(DuplicateStatus status) {
        this.status = Objects.requireNonNull(status, "status");
    }

    public Long getId() {
        return id;
    }

    public Long getCustomerAId() {
        return customerAId;
    }

    public Long getCustomerBId() {
        return customerBId;
    }

    public Long getProductAId() {
        return productAId;
    }

    public Long getProductBId() {
        return productBId;
    }

    public double getSimilarity() {
        return similarity;
    }

    public DuplicateStatus getStatus() {
        return status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public boolean isCustomerPair() {
        return customerAId != null && customerBId != null;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DuplicatePair that)) {
            return false;
        }
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
