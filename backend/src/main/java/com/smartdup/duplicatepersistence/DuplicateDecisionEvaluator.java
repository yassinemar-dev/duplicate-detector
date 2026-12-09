package com.smartdup.duplicatepersistence;

import com.smartdup.dto.CandidateCustomerResponse;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure decision logic for Phase 6.4. It applies the explicit persistence
 * threshold to already-scored candidates and normalizes pair identity.
 *
 * <p>This class reads no database, calls no model and writes nothing.</p>
 */
public final class DuplicateDecisionEvaluator {

    private DuplicateDecisionEvaluator() {
    }

    public static Map<DuplicatePairKey, QualifyingDuplicatePair> decide(
            long sourceCustomerId,
            List<CandidateCustomerResponse> candidates,
            double decisionThreshold) {

        if (sourceCustomerId <= 0) {
            throw new IllegalArgumentException("sourceCustomerId must be positive");
        }
        if (!Double.isFinite(decisionThreshold) || decisionThreshold < 0.0 || decisionThreshold > 1.0) {
            throw new IllegalArgumentException("decisionThreshold must be between 0.0 and 1.0");
        }
        Objects.requireNonNull(candidates, "candidates must not be null");

        Map<DuplicatePairKey, QualifyingDuplicatePair> qualified = new LinkedHashMap<>();
        for (CandidateCustomerResponse candidate : candidates) {
            if (candidate.customerId() == sourceCustomerId) {
                continue;
            }
            if (candidate.hybridScore() < decisionThreshold) {
                continue;
            }

            DuplicatePairKey key = DuplicatePairKey.of(sourceCustomerId, candidate.customerId());
            QualifyingDuplicatePair decision = new QualifyingDuplicatePair(
                    key,
                    sourceCustomerId,
                    candidate.customerId(),
                    candidate.embeddingSimilarity(),
                    candidate.nameSimilarity(),
                    candidate.emailSimilarity(),
                    candidate.phoneSimilarity(),
                    candidate.addressSimilarity(),
                    candidate.hybridScore(),
                    candidate.confidence());
            qualified.merge(key, decision, DuplicateDecisionEvaluator::prefer);
        }
        return qualified;
    }

    /**
     * Keeps the higher-scoring discovery direction for a logically identical
     * pair. Ties use the lower source ID so repeated runs are deterministic.
     */
    public static QualifyingDuplicatePair prefer(QualifyingDuplicatePair current,
                                                 QualifyingDuplicatePair candidate) {
        int scoreComparison = Double.compare(candidate.hybridScore(), current.hybridScore());
        if (scoreComparison > 0) {
            return candidate;
        }
        if (scoreComparison < 0) {
            return current;
        }
        return candidate.sourceCustomerId() < current.sourceCustomerId() ? candidate : current;
    }
}
