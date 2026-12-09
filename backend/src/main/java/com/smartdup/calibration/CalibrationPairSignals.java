package com.smartdup.calibration;

import com.smartdup.service.FieldSimilarityService;

/**
 * Builds pair signals from one labelled pair and one embedding-similarity
 * value. The field similarities are delegated to the same production service
 * used by {@code HybridDuplicateScoringService}.
 */
public final class CalibrationPairSignals {

    private CalibrationPairSignals() {
    }

    public static PairSignals of(CalibrationPair pair,
                                 double embeddingSimilarity,
                                 FieldSimilarityService fieldSimilarityService) {
        var left = pair.left();
        var right = pair.right();

        return new PairSignals(
                left.getId(), right.getId(), pair.positive(),
                embeddingSimilarity,
                fieldSimilarityService.nameSimilarity(left.getFullName(), right.getFullName()),
                fieldSimilarityService.emailSimilarity(left.getEmail(), right.getEmail()),
                fieldSimilarityService.phoneSimilarity(left.getPhone(), right.getPhone()),
                fieldSimilarityService.addressSimilarity(left.getAddress(), right.getAddress()));
    }
}
