package com.smartdup.calibration;

/**
 * One weight configuration under evaluation. Weights must be finite,
 * non-negative and sum to {@code 1.0} within {@code 1e-6}; this mirrors the
 * production {@code app.duplicate.scoring} validation.
 */
public record CalibrationWeights(double embedding,
                                 double name,
                                 double email,
                                 double phone,
                                 double address) {

    private static final double SUM_TOLERANCE = 1e-6;

    public CalibrationWeights {
        validate("embedding", embedding);
        validate("name", name);
        validate("email", email);
        validate("phone", phone);
        validate("address", address);
        double sum = embedding + name + email + phone + address;
        if (Math.abs(sum - 1.0) > SUM_TOLERANCE) {
            throw new IllegalArgumentException(
                    "calibration weights must sum to 1.0 but sum to " + sum);
        }
    }

    public double hybrid(PairSignals signals) {
        if (signals == null) {
            throw new IllegalArgumentException("signals must not be null");
        }
        double score = embedding * signals.embeddingSimilarity()
                + name * signals.nameSimilarity()
                + email * signals.emailSimilarity()
                + phone * signals.phoneSimilarity()
                + address * signals.addressSimilarity();
        return Math.max(0.0, Math.min(1.0, score));
    }

    private static void validate(String field, double value) {
        if (!Double.isFinite(value) || value < 0.0) {
            throw new IllegalArgumentException(
                    "calibration weight " + field + " must be finite and non-negative");
        }
    }
}
