package com.smartdup.repository;

import java.util.List;

/**
 * pgvector-backed candidate lookup for customer embeddings.
 */
public interface CandidateEmbeddingRepository {

    /**
     * Finds active embeddings of the same model near the source customer's
     * active embedding.
     *
     * @param customerId    source customer
     * @param model         embedding model to compare
     * @param minSimilarity clamped cosine similarity lower bound, 0..1
     * @param topK          maximum number of distinct customers
     */
    List<CandidateMatch> findSimilarCustomers(long customerId,
                                              String model,
                                              double minSimilarity,
                                              int topK);
}
