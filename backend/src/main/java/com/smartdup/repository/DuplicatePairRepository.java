package com.smartdup.repository;

import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DuplicatePairRepository extends JpaRepository<DuplicatePair, Long> {

    Page<DuplicatePair> findByStatus(DuplicateStatus status, Pageable pageable);

    long countByStatus(DuplicateStatus status);

    @Query("select avg(p.similarity) from DuplicatePair p")
    Double averageSimilarity();

    /**
     * Checks whether either (first, second) or (second, first) is already
     * stored. The canonical ordering is expressed in SQL so the application
     * check matches the V3 unique expression index exactly.
     */
    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM duplicate_pairs
                WHERE customer_a_id IS NOT NULL
                  AND customer_b_id IS NOT NULL
                  AND LEAST(customer_a_id, customer_b_id)
                      = LEAST(:firstCustomerId, :secondCustomerId)
                  AND GREATEST(customer_a_id, customer_b_id)
                      = GREATEST(:firstCustomerId, :secondCustomerId)
            )
            """, nativeQuery = true)
    boolean existsByCanonicalCustomerPair(
            @Param("firstCustomerId") long firstCustomerId,
            @Param("secondCustomerId") long secondCustomerId);
}
