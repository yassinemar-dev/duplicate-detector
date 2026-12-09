package com.smartdup.service;

import com.smartdup.config.DuplicateScoringProperties;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.entity.Customer;
import org.springframework.stereotype.Service;

/**
 * Combines semantic embedding similarity with deterministic field signals.
 *
 * <pre>
 * hybrid = embeddingWeight * embeddingSimilarity
 *        + nameWeight      * nameSimilarity
 *        + emailWeight     * emailSimilarity
 *        + phoneWeight     * phoneSimilarity
 *        + addressWeight   * addressSimilarity
 * </pre>
 *
 * <p>Weights come from {@code app.duplicate.scoring} and are validated to sum
 * to approximately {@code 1.0} at startup. A missing field contributes
 * {@code 0.0} through {@link FieldSimilarityService}; its weight is not
 * redistributed, so absent data cannot inflate a score.</p>
 */
@Service
public class HybridDuplicateScoringService {

    private final FieldSimilarityService fieldSimilarityService;
    private final DuplicateScoringProperties properties;

    public HybridDuplicateScoringService(FieldSimilarityService fieldSimilarityService,
                                         DuplicateScoringProperties properties) {
        this.fieldSimilarityService = fieldSimilarityService;
        this.properties = properties;
    }

    public HybridScore score(Customer source, Customer candidate, double embeddingSimilarity) {
        if (source == null || candidate == null) {
            throw new IllegalArgumentException("source and candidate must not be null");
        }

        double embedding = clamp01(embeddingSimilarity);
        double name = fieldSimilarityService.nameSimilarity(
                source.getFullName(), candidate.getFullName());
        double email = fieldSimilarityService.emailSimilarity(
                source.getEmail(), candidate.getEmail());
        double phone = fieldSimilarityService.phoneSimilarity(
                source.getPhone(), candidate.getPhone());
        double address = fieldSimilarityService.addressSimilarity(
                source.getAddress(), candidate.getAddress());

        double hybrid = properties.embeddingWeight() * embedding
                + properties.nameWeight() * name
                + properties.emailWeight() * email
                + properties.phoneWeight() * phone
                + properties.addressWeight() * address;
        hybrid = clamp01(hybrid);

        return new HybridScore(embedding, name, email, phone, address, hybrid,
                classify(hybrid));
    }

    /**
     * Initial engineering bands from configuration. They are not statistically
     * validated against the labelled seed duplicates yet.
     */
    public DuplicateConfidence classify(double score) {
        double clamped = clamp01(score);
        if (clamped >= properties.highThreshold()) {
            return DuplicateConfidence.HIGH;
        }
        if (clamped >= properties.mediumThreshold()) {
            return DuplicateConfidence.MEDIUM;
        }
        return DuplicateConfidence.LOW;
    }

    public DuplicateScoringProperties properties() {
        return properties;
    }

    private static double clamp01(double value) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
