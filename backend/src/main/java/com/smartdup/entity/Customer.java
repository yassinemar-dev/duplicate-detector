package com.smartdup.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Maps the existing {@code customers} table. Timestamps are populated by the
 * database defaults/trigger and are therefore not insertable or updatable from
 * JPA.
 */
@Entity
@Table(name = "customers")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "full_name", nullable = false, columnDefinition = "text")
    private String fullName;

    @Column(name = "email", columnDefinition = "text")
    private String email;

    @Column(name = "phone", columnDefinition = "text")
    private String phone;

    @Column(name = "address", columnDefinition = "text")
    private String address;

    @Column(name = "city", columnDefinition = "text")
    private String city;

    @Column(name = "is_seed_duplicate", nullable = false)
    private boolean seedDuplicate;

    @Column(name = "original_id")
    private Long originalId;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime updatedAt;

    protected Customer() {
        // Required by JPA.
    }

    public Customer(String fullName,
                    String email,
                    String phone,
                    String address,
                    String city,
                    boolean seedDuplicate,
                    Long originalId) {
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.city = city;
        this.seedDuplicate = seedDuplicate;
        this.originalId = originalId;
    }

    public Long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddress() {
        return address;
    }

    public String getCity() {
        return city;
    }

    public boolean isSeedDuplicate() {
        return seedDuplicate;
    }

    public Long getOriginalId() {
        return originalId;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Customer customer)) {
            return false;
        }
        return id != null && Objects.equals(id, customer.id);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
