package com.smartdup.repository;

import com.smartdup.entity.DuplicateReview;
import com.smartdup.entity.ReviewDecision;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DuplicateReviewRepository extends JpaRepository<DuplicateReview, Long> {

    long countByDecision(ReviewDecision decision);

    Page<DuplicateReview> findByDuplicatePairId(Long duplicatePairId, Pageable pageable);
}
