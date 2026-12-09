package com.smartdup.service;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingBatchResponse;
import com.smartdup.dto.EmbeddingFailureResponse;
import com.smartdup.dto.EmbeddingGenerationStatus;
import com.smartdup.entity.Customer;
import com.smartdup.exception.BadRequestException;
import com.smartdup.repository.CustomerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * Pages through customers in configurable batches and delegates each customer
 * to {@link EmbeddingGenerationService}, which owns the per-customer
 * transaction.
 *
 * <p>A failure only rolls back that customer's transaction. It is added to the
 * response and logged, so no failed record is silently lost and a later run can
 * retry it.</p>
 */
@Service
public class EmbeddingBatchService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingBatchService.class);

    private final CustomerRepository customerRepository;
    private final EmbeddingGenerationService generationService;
    private final int defaultBatchSize;

    public EmbeddingBatchService(CustomerRepository customerRepository,
                                 EmbeddingGenerationService generationService,
                                 @Value("${app.embedding.batch-size:25}") int defaultBatchSize) {
        this.customerRepository = customerRepository;
        this.generationService = generationService;
        this.defaultBatchSize = defaultBatchSize;
    }

    /**
     * @param requestedBatchSize optional batch/page size; defaults to
     *                           {@code app.embedding.batch-size}
     * @param maxCustomers       optional cap, useful for controlled smoke runs;
     *                           {@code null} means every customer
     */
    public EmbeddingBatchResponse generateAll(Integer requestedBatchSize, Integer maxCustomers) {
        int batchSize = requestedBatchSize == null ? defaultBatchSize : requestedBatchSize;
        if (batchSize < 1) {
            throw new BadRequestException("batchSize must be at least 1");
        }
        if (maxCustomers != null && maxCustomers < 1) {
            throw new BadRequestException("maxCustomers must be at least 1");
        }

        long totalCustomers = customerRepository.count();
        long selectedCustomers = maxCustomers == null
                ? totalCustomers
                : Math.min(totalCustomers, maxCustomers);

        long processed = 0;
        long generated = 0;
        long skipped = 0;
        long reused = 0;
        long failed = 0;
        List<EmbeddingFailureResponse> failures = new ArrayList<>();
        long startedAt = System.nanoTime();

        int pageNumber = 0;
        boolean done = false;
        while (!done && processed < selectedCustomers) {
            Pageable pageable = PageRequest.of(pageNumber, batchSize, Sort.by("id").ascending());
            Page<Customer> page = customerRepository.findAll(pageable);
            if (page.isEmpty()) {
                break;
            }

            for (Customer customer : page.getContent()) {
                if (processed >= selectedCustomers) {
                    done = true;
                    break;
                }
                try {
                    CustomerEmbeddingResponse result = generationService.generateForCustomer(customer.getId());
                    switch (result.status()) {
                        case GENERATED -> generated++;
                        case SKIPPED -> skipped++;
                        case REUSED -> reused++;
                    }
                } catch (RuntimeException ex) {
                    failed++;
                    String message = failureMessage(ex);
                    failures.add(new EmbeddingFailureResponse(customer.getId(), message));
                    log.warn("Embedding generation failed for customer {}: {}", customer.getId(), message, ex);
                }
                processed++;
            }

            log.info("Embedding batch {}/{} complete: processed={}/{}, generated={}, skipped={}, reused={}, failed={}",
                    pageNumber + 1, (selectedCustomers + batchSize - 1) / batchSize,
                    processed, selectedCustomers, generated, skipped, reused, failed);

            if (page.isLast()) {
                done = true;
            }
            pageNumber++;
        }

        long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
        log.info("Embedding run finished: selected={}, processed={}, generated={}, skipped={}, reused={}, failed={}, durationMs={}",
                selectedCustomers, processed, generated, skipped, reused, failed, durationMs);

        return new EmbeddingBatchResponse(
                batchSize,
                totalCustomers,
                selectedCustomers,
                processed,
                generated,
                skipped,
                reused,
                failed,
                durationMs,
                List.copyOf(failures));
    }

    private String failureMessage(RuntimeException ex) {
        return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
    }
}
