package com.smartdup.duplicatepersistence;

import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.repository.RecordEmbeddingRepository;
import com.smartdup.service.CandidateRetrievalService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs the existing candidate retrieval and hybrid scoring pipeline for every
 * customer with an active production embedding, then applies the explicitly
 * configured persistence decision threshold.
 *
 * <p>This service is read-only. It never uses {@code original_id}, never calls
 * Ollama and never writes a duplicate pair.</p>
 */
@Service
@Transactional(readOnly = true)
public class DuplicateDecisionService {

    private final CandidateRetrievalService candidateRetrievalService;
    private final RecordEmbeddingRepository embeddingRepository;
    private final DuplicateScoringProperties scoringProperties;
    private final DuplicatePersistenceProperties persistenceProperties;
    private final String model;

    public DuplicateDecisionService(CandidateRetrievalService candidateRetrievalService,
                                    RecordEmbeddingRepository embeddingRepository,
                                    DuplicateScoringProperties scoringProperties,
                                    DuplicatePersistenceProperties persistenceProperties,
                                    @Value("${app.embedding.model}") String model) {
        this.candidateRetrievalService = candidateRetrievalService;
        this.embeddingRepository = embeddingRepository;
        this.scoringProperties = scoringProperties;
        this.persistenceProperties = persistenceProperties;
        this.model = model;
    }

    public DuplicateDecisionResult evaluateAll() {
        List<Long> sourceCustomerIds = embeddingRepository.findActiveCustomerIdsByModel(model);

        Map<DuplicatePairKey, QualifyingDuplicatePair> qualified = new LinkedHashMap<>();
        for (Long sourceCustomerId : sourceCustomerIds) {
            CandidateSearchResponse candidates = candidateRetrievalService.findCandidates(
                    sourceCustomerId,
                    persistenceProperties.topK(),
                    persistenceProperties.minSimilarity());

            Map<DuplicatePairKey, QualifyingDuplicatePair> fromSource =
                    DuplicateDecisionEvaluator.decide(
                            sourceCustomerId,
                            candidates.results(),
                            persistenceProperties.decisionThreshold());
            fromSource.forEach((key, decision) ->
                    qualified.merge(key, decision, DuplicateDecisionEvaluator::prefer));
        }

        List<QualifyingDuplicatePair> pairs = qualified.values().stream()
                .sorted(Comparator
                        .comparingLong((QualifyingDuplicatePair pair) -> pair.pairKey().firstCustomerId())
                        .thenComparingLong(pair -> pair.pairKey().secondCustomerId()))
                .toList();

        DuplicateDecisionResult.Config config = DuplicateDecisionResult.Config.from(
                model, scoringProperties, persistenceProperties);
        return new DuplicateDecisionResult(config, sourceCustomerIds.size(), pairs);
    }
}
