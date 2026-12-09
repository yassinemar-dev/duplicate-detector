package com.smartdup.service;

import com.smartdup.dto.EmbeddingStatsResponse;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class EmbeddingStatsService {

    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final String model;
    private final int dimensions;

    public EmbeddingStatsService(CustomerRepository customerRepository,
                                 RecordEmbeddingRepository embeddingRepository,
                                 @Value("${app.embedding.model}") String model,
                                 @Value("${app.embedding.dimensions}") int dimensions) {
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.model = model;
        this.dimensions = dimensions;
    }

    public EmbeddingStatsResponse stats() {
        long totalCustomers = customerRepository.count();
        long customersWithActive = embeddingRepository.countByModelAndActiveTrue(model);
        long totalEmbeddings = embeddingRepository.count();
        long activeEmbeddings = embeddingRepository.countByActiveTrue();

        return new EmbeddingStatsResponse(
                model,
                dimensions,
                totalCustomers,
                customersWithActive,
                Math.max(0, totalCustomers - customersWithActive),
                totalEmbeddings,
                activeEmbeddings,
                Math.max(0, totalEmbeddings - activeEmbeddings));
    }
}
