package com.smartdup.calibration;

import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.service.HybridDuplicateScoringService;

import java.util.List;

/**
 * Counts of confidence bands produced by the current production classifier.
 *
 * <p>The classifier is injected so the bands are exactly the production
 * HIGH/MEDIUM/LOW rule; evaluation never substitutes a calibration-only rule.
 * </p>
 */
public record ConfidenceCounts(long high, long medium, long low) {

    public static ConfidenceCounts of(List<Double> scores,
                                      HybridDuplicateScoringService classifier) {
        long high = 0;
        long medium = 0;
        long low = 0;
        for (Double score : scores) {
            DuplicateConfidence confidence = classifier.classify(score == null ? 0.0 : score);
            switch (confidence) {
                case HIGH -> high++;
                case MEDIUM -> medium++;
                case LOW -> low++;
            }
        }
        return new ConfidenceCounts(high, medium, low);
    }

    public long total() {
        return high + medium + low;
    }
}
