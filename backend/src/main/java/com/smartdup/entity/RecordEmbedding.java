package com.smartdup.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.generator.EventType;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Canonical embedding store. A row belongs to exactly one customer or
 * product, which is enforced by {@code record_embeddings_one_owner} in the
 * database as well.
 *
 * <p>The vector is mapped with Hibernate's pgvector support
 * ({@code @JdbcTypeCode(SqlTypes.VECTOR)}). Embedding generation is performed
 * by the embedding pipeline; read-only similarity retrieval is implemented in
 * {@link CandidateEmbeddingRepository}.</p>
 */
@Entity
@Table(name = "record_embeddings")
public class RecordEmbedding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "product_id")
    private Long productId;

    @Column(name = "model", nullable = false, length = 100)
    private String model;

    @Column(name = "dimensions", nullable = false)
    private Short dimensions;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "content_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String contentHash;

    @Column(name = "entity_version", nullable = false)
    private Long entityVersion;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @JdbcTypeCode(SqlTypes.VECTOR)
    @Column(name = "embedding", nullable = false, columnDefinition = "vector(768)")
    private float[] embedding;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected RecordEmbedding() {
        // Required by JPA.
    }

    public RecordEmbedding(Long customerId,
                           Long productId,
                           String model,
                           short dimensions,
                           String contentHash,
                           long entityVersion,
                           boolean active,
                           float[] embedding) {
        this.customerId = customerId;
        this.productId = productId;
        this.model = model;
        this.dimensions = dimensions;
        this.contentHash = contentHash;
        this.entityVersion = entityVersion;
        this.active = active;
        this.embedding = embedding;
    }

    public Long getId() {
        return id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public Long getProductId() {
        return productId;
    }

    public String getModel() {
        return model;
    }

    public Short getDimensions() {
        return dimensions;
    }

    public String getContentHash() {
        return contentHash;
    }

    public Long getEntityVersion() {
        return entityVersion;
    }

    public boolean isActive() {
        return active;
    }

    public float[] getEmbedding() {
        return embedding;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * Marks this embedding as superseded. The row is kept so previous content
     * versions remain auditable; only one row per customer/model may be active.
     */
    public void deactivate() {
        this.active = false;
    }

    /**
     * Re-activates a previously stored vector, for example when a customer's
     * content reverts to an earlier version.
     */
    public void activate() {
        this.active = true;
    }

    /**
     * Records the logical content version associated with this embedding.
     */
    public void updateEntityVersion(long entityVersion) {
        this.entityVersion = entityVersion;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RecordEmbedding that)) {
            return false;
        }
        return id != null && Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
