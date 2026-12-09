package com.smartdup.candidaterecall;

/**
 * Immutable key for one candidate-generation query configuration.
 */
public record CandidateRecallQueryKey(double minSimilarity, int topK) {
}
