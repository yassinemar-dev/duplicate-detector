package com.smartdup.repository;

import com.smartdup.entity.RecordEmbedding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RecordEmbeddingRepository extends JpaRepository<RecordEmbedding, Long>,
        CandidateEmbeddingRepository {

    long countByActiveTrue();

    Optional<RecordEmbedding> findByCustomerIdAndModelAndActiveTrue(Long customerId, String model);

    Optional<RecordEmbedding> findByCustomerIdAndModelAndContentHash(Long customerId,
                                                                    String model,
                                                                    String contentHash);

    @Query("""
            select coalesce(max(e.entityVersion), 0)
            from RecordEmbedding e
            where e.customerId = :customerId and e.model = :model
            """)
    long findMaxEntityVersion(@Param("customerId") Long customerId, @Param("model") String model);

    long countByModelAndActiveTrue(String model);

    long countByCustomerId(Long customerId);

    long countByCustomerIdIsNotNull();

    @Query("""
            select e.customerId
            from RecordEmbedding e
            where e.customerId is not null
              and e.model = :model
              and e.active = true
            order by e.customerId
            """)
    List<Long> findActiveCustomerIdsByModel(@Param("model") String model);
}
