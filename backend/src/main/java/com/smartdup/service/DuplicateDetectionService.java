package com.smartdup.service;

import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.dto.DuplicateDetectionPair;
import com.smartdup.dto.DuplicateDetectionResponse;
import com.smartdup.duplicatepersistence.DuplicateDecisionEvaluator;
import com.smartdup.duplicatepersistence.DuplicatePairKey;
import com.smartdup.duplicatepersistence.QualifyingDuplicatePair;
import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controlled duplicate detection for the demo/review workflow.
 *
 * <p>DRY_RUN evaluates candidates and reports counts only. PERSIST inserts only
 * new qualifying canonical pairs as PENDING. Existing pairs are never modified,
 * so reviewed statuses are preserved. This reuses the existing retrieval and
 * scoring services and does not change scoring, embedding or calibration logic.</p>
 */
@Service
public class DuplicateDetectionService {

    static final int MAX_SAMPLE = 20;

    private final CandidateRetrievalService candidateRetrievalService;
    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final DuplicatePairRepository duplicatePairRepository;
    private final DuplicatePersistenceProperties persistenceProperties;
    private final String model;

    public DuplicateDetectionService(CandidateRetrievalService candidateRetrievalService,
                                     CustomerRepository customerRepository,
                                     RecordEmbeddingRepository embeddingRepository,
                                     DuplicatePairRepository duplicatePairRepository,
                                     DuplicatePersistenceProperties persistenceProperties,
                                     @Value("${app.embedding.model}") String model) {
        this.candidateRetrievalService = candidateRetrievalService;
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.duplicatePairRepository = duplicatePairRepository;
        this.persistenceProperties = persistenceProperties;
        this.model = model;
    }

    @Transactional(readOnly = true)
    public DuplicateDetectionResponse dryRun(Long customerId, int page, int size) {
        DetectionAccumulator acc = evaluate(customerId, page, size);
        return response("DRY_RUN", acc, 0, countExisting(acc.qualifyingPairs()));
    }

    @Transactional
    public DuplicateDetectionResponse persist(Long customerId, int page, int size) {
        DetectionAccumulator acc = evaluate(customerId, page, size);

        int inserted = 0;
        int alreadyExisting = 0;
        for (QualifyingDuplicatePair pair : acc.qualifyingPairs()) {
            DuplicatePairKey key = pair.pairKey();
            if (duplicatePairRepository.existsByCanonicalCustomerPair(
                    key.firstCustomerId(), key.secondCustomerId())) {
                alreadyExisting++;
                continue;
            }
            duplicatePairRepository.saveAndFlush(new DuplicatePair(
                    key.firstCustomerId(),
                    key.secondCustomerId(),
                    null,
                    null,
                    pair.hybridScore(),
                    DuplicateStatus.PENDING));
            inserted++;
        }

        return response("PERSIST", acc, inserted, alreadyExisting);
    }

    private DetectionAccumulator evaluate(Long customerId, int page, int size) {
        List<Long> sourceIds = resolveSourceIds(customerId, page, size);
        Map<DuplicatePairKey, QualifyingDuplicatePair> qualifying = new LinkedHashMap<>();
        int candidatesEvaluated = 0;
        int skippedNoEmbedding = 0;

        for (Long sourceId : sourceIds) {
            if (embeddingRepository.findByCustomerIdAndModelAndActiveTrue(sourceId, model).isEmpty()) {
                skippedNoEmbedding++;
                continue;
            }

            CandidateSearchResponse candidates = candidateRetrievalService.findCandidates(
                    sourceId,
                    persistenceProperties.topK(),
                    persistenceProperties.minSimilarity());
            candidatesEvaluated += candidates.totalCandidates();

            Map<DuplicatePairKey, QualifyingDuplicatePair> fromSource =
                    DuplicateDecisionEvaluator.decide(
                            sourceId,
                            candidates.results(),
                            persistenceProperties.decisionThreshold());
            fromSource.forEach((key, decision) ->
                    qualifying.merge(key, decision, DuplicateDecisionEvaluator::prefer));
        }

        List<QualifyingDuplicatePair> pairs = qualifying.values().stream()
                .sorted(Comparator
                        .comparingLong((QualifyingDuplicatePair pair) -> pair.pairKey().firstCustomerId())
                        .thenComparingLong(pair -> pair.pairKey().secondCustomerId()))
                .toList();
        return new DetectionAccumulator(sourceIds.size(), candidatesEvaluated, skippedNoEmbedding, pairs);
    }

    private List<Long> resolveSourceIds(Long customerId, int page, int size) {
        if (customerId != null) {
            customerRepository.findById(customerId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Customer " + customerId + " was not found"));
            return List.of(customerId);
        }
        return customerRepository.findAll(PageRequest.of(page, size, Sort.by("id")))
                .getContent()
                .stream()
                .map(Customer::getId)
                .toList();
    }

    private int countExisting(List<QualifyingDuplicatePair> pairs) {
        int count = 0;
        for (QualifyingDuplicatePair pair : pairs) {
            if (duplicatePairRepository.existsByCanonicalCustomerPair(
                    pair.pairKey().firstCustomerId(), pair.pairKey().secondCustomerId())) {
                count++;
            }
        }
        return count;
    }

    private DuplicateDetectionResponse response(String mode,
                                                DetectionAccumulator acc,
                                                int inserted,
                                                int alreadyExisting) {
        List<DuplicateDetectionPair> sample = acc.qualifyingPairs().stream()
                .limit(MAX_SAMPLE)
                .map(pair -> new DuplicateDetectionPair(
                        pair.pairKey().firstCustomerId(),
                        pair.pairKey().secondCustomerId(),
                        pair.hybridScore()))
                .toList();
        return new DuplicateDetectionResponse(
                mode,
                acc.sourcesScanned(),
                acc.candidatesEvaluated(),
                acc.qualifyingPairs().size(),
                inserted,
                alreadyExisting,
                acc.skippedNoEmbedding(),
                persistenceProperties.decisionThreshold(),
                sample);
    }

    private record DetectionAccumulator(
            int sourcesScanned,
            int candidatesEvaluated,
            int skippedNoEmbedding,
            List<QualifyingDuplicatePair> qualifyingPairs) {
        int alreadyExistingCount() {
            // Only used for dry-run response precomputation in service; kept here
            // for clarity but actual count is computed by caller when needed.
            return 0;
        }
    }
}
