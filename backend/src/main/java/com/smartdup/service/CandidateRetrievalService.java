package com.smartdup.service;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.entity.Customer;
import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.repository.CandidateMatch;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Read-only candidate retrieval and hybrid scoring. This service never calls
 * Ollama, never creates or changes embeddings, and never persists
 * {@code duplicate_pairs}.
 */
@Service
@Transactional(readOnly = true)
public class CandidateRetrievalService {

    static final int MAX_TOP_K = 50;

    private final CustomerRepository customerRepository;
    private final RecordEmbeddingRepository embeddingRepository;
    private final HybridDuplicateScoringService scoringService;
    private final String model;

    public CandidateRetrievalService(CustomerRepository customerRepository,
                                     RecordEmbeddingRepository embeddingRepository,
                                     HybridDuplicateScoringService scoringService,
                                     @Value("${app.embedding.model}") String model) {
        this.customerRepository = customerRepository;
        this.embeddingRepository = embeddingRepository;
        this.scoringService = scoringService;
        this.model = model;
    }

    public CandidateSearchResponse findCandidates(long customerId,
                                                  int topK,
                                                  double minSimilarity) {
        validateParameters(topK, minSimilarity);

        Customer source = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer " + customerId + " was not found"));

        embeddingRepository.findByCustomerIdAndModelAndActiveTrue(customerId, model)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Active embedding for customer " + customerId
                                + " and model '" + model + "' was not found"));

        // topK and minSimilarity are applied to the embedding search first; the
        // returned set is then scored and re-ordered by hybrid score.
        List<CandidateMatch> matches = embeddingRepository.findSimilarCustomers(
                customerId, model, minSimilarity, topK);
        if (matches.isEmpty()) {
            return new CandidateSearchResponse(customerId, model, List.of(), 0);
        }

        Map<Long, Customer> candidates = customerRepository
                .findAllById(matches.stream().map(CandidateMatch::customerId).toList())
                .stream()
                .collect(Collectors.toMap(Customer::getId, Function.identity()));

        List<CandidateCustomerResponse> results = matches.stream()
                .filter(match -> candidates.containsKey(match.customerId()))
                .map(match -> toResponse(source, candidates.get(match.customerId()), match))
                .sorted(Comparator
                        .comparingDouble(CandidateCustomerResponse::hybridScore).reversed()
                        .thenComparing(Comparator
                                .comparingDouble(CandidateCustomerResponse::embeddingSimilarity)
                                .reversed())
                        .thenComparingLong(CandidateCustomerResponse::customerId))
                .toList();

        return new CandidateSearchResponse(customerId, model, results, results.size());
    }

    private CandidateCustomerResponse toResponse(Customer source,
                                                 Customer candidate,
                                                 CandidateMatch match) {
        HybridScore score = scoringService.score(source, candidate, match.similarity());
        return new CandidateCustomerResponse(
                match.customerId(),
                match.embeddingModel(),
                match.cosineDistance(),
                score.embeddingSimilarity(),
                score.nameSimilarity(),
                score.emailSimilarity(),
                score.phoneSimilarity(),
                score.addressSimilarity(),
                score.hybridScore(),
                score.confidence());
    }

    private void validateParameters(int topK, double minSimilarity) {
        if (topK < 1 || topK > MAX_TOP_K) {
            throw new BadRequestException(
                    "topK must be between 1 and " + MAX_TOP_K);
        }
        if (!Double.isFinite(minSimilarity) || minSimilarity < 0.0 || minSimilarity > 1.0) {
            throw new BadRequestException("minSimilarity must be between 0.0 and 1.0");
        }
    }
}
