package com.smartdup.service;

import com.smartdup.dto.DuplicateConfidence;

/**
 * Structured result of hybrid duplicate scoring for one source/candidate pair.
 */
public record HybridScore(
        double embeddingSimilarity,
        double nameSimilarity,
        double emailSimilarity,
        double phoneSimilarity,
        double addressSimilarity,
        double hybridScore,
        DuplicateConfidence confidence) {
}
