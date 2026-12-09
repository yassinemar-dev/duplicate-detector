package com.smartdup.service;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingGenerationStatus;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Optional;

/**
 * Orchestrates embedding generation for a single customer.
 *
 * <p>The active embedding is only superseded after the model call succeeds, so
 * an Ollama outage leaves the previous vector usable. Superseded rows are
 * deactivated rather than deleted, and the database's partial unique index
 * guarantees at most one active vector per customer/model.</p>
 */
@Service
public class EmbeddingGenerationService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingGenerationService.class);

    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final TextRepresentationBuilder textRepresentationBuilder;
    private final ContentHashService contentHashService;
    private final EmbeddingService embeddingService;
    private final String model;

    public EmbeddingGenerationService(CustomerRepository customerRepository,
                                      RecordEmbeddingRepository embeddingRepository,
                                      TextRepresentationBuilder textRepresentationBuilder,
                                      ContentHashService contentHashService,
                                      EmbeddingService embeddingService,
                                      @Value("${app.embedding.model}") String model) {
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.textRepresentationBuilder = textRepresentationBuilder;
        this.contentHashService = contentHashService;
        this.embeddingService = embeddingService;
        this.model = model;
    }

    @Transactional
    public CustomerEmbeddingResponse generateForCustomer(long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer " + customerId + " was not found"));

        String text = textRepresentationBuilder.build(customer);
        if (!StringUtils.hasText(text)) {
            throw new BadRequestException("Customer " + customerId + " has no embeddable content");
        }
        String contentHash = contentHashService.sha256(text);

        Optional<RecordEmbedding> active = embeddingRepository
                .findByCustomerIdAndModelAndActiveTrue(customerId, model);

        if (active.isPresent() && contentHash.equals(active.get().getContentHash())) {
            log.debug("Skipping unchanged embedding for customer {} (model {}, hash {})",
                    customerId, model, contentHash);
            return CustomerEmbeddingResponse.from(active.get(), EmbeddingGenerationStatus.SKIPPED);
        }

        // Re-using an existing row for a previously seen content version avoids
        // both a redundant model call and a duplicate (customer, model, hash)
        // row, which the schema forbids.
        Optional<RecordEmbedding> previousVersion = embeddingRepository
                .findByCustomerIdAndModelAndContentHash(customerId, model, contentHash);
        long nextVersion = embeddingRepository.findMaxEntityVersion(customerId, model) + 1;

        if (previousVersion.isPresent()) {
            deactivate(active);
            RecordEmbedding embedding = previousVersion.get();
            embedding.activate();
            embedding.updateEntityVersion(nextVersion);
            RecordEmbedding saved = embeddingRepository.saveAndFlush(embedding);
            log.info("Re-activated embedding {} for customer {} (model {}, version {}, hash {})",
                    saved.getId(), customerId, model, nextVersion, contentHash);
            return CustomerEmbeddingResponse.from(saved, EmbeddingGenerationStatus.REUSED);
        }

        // Call the model before touching the active row. If Ollama fails, the
        // transaction rolls back and the previous active embedding survives.
        float[] vector = embeddingService.embed(text);
        deactivate(active);
        RecordEmbedding embedding = new RecordEmbedding(
                customerId,
                null,
                model,
                (short) vector.length,
                contentHash,
                nextVersion,
                true,
                vector);
        RecordEmbedding saved = embeddingRepository.saveAndFlush(embedding);
        log.info("Stored embedding {} for customer {} (model {}, version {}, dimensions {}, hash {})",
                saved.getId(), customerId, model, nextVersion, vector.length, contentHash);
        return CustomerEmbeddingResponse.from(saved, EmbeddingGenerationStatus.GENERATED);
    }

    private void deactivate(Optional<RecordEmbedding> active) {
        active.ifPresent(embedding -> {
            embedding.deactivate();
            // Flush before activating/inserting the replacement so the partial
            // unique index never sees two active rows, even transiently.
            embeddingRepository.flush();
        });
    }
}
