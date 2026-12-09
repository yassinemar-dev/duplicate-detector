package com.smartdup.service;

import com.smartdup.dto.DashboardStatsResponse;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.DuplicateReviewRepository;
import com.smartdup.repository.ProductRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final RecordEmbeddingRepository recordEmbeddingRepository;
    private final DuplicatePairRepository duplicatePairRepository;
    private final DuplicateReviewRepository duplicateReviewRepository;

    public DashboardService(CustomerRepository customerRepository,
                            ProductRepository productRepository,
                            RecordEmbeddingRepository recordEmbeddingRepository,
                            DuplicatePairRepository duplicatePairRepository,
                            DuplicateReviewRepository duplicateReviewRepository) {
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.recordEmbeddingRepository = recordEmbeddingRepository;
        this.duplicatePairRepository = duplicatePairRepository;
        this.duplicateReviewRepository = duplicateReviewRepository;
    }

    public DashboardStatsResponse stats() {
        return new DashboardStatsResponse(
                customerRepository.count(),
                customerRepository.countBySeedDuplicateTrue(),
                customerRepository.countBySeedDuplicateFalse(),
                productRepository.count(),
                productRepository.countByActiveTrue(),
                recordEmbeddingRepository.count(),
                recordEmbeddingRepository.countByActiveTrue(),
                duplicatePairRepository.count(),
                duplicatePairRepository.countByStatus(DuplicateStatus.PENDING),
                duplicatePairRepository.countByStatus(DuplicateStatus.CONFIRMED),
                duplicatePairRepository.countByStatus(DuplicateStatus.REJECTED),
                duplicatePairRepository.countByStatus(DuplicateStatus.SKIPPED),
                duplicateReviewRepository.count(),
                duplicatePairRepository.averageSimilarity());
    }
}
