package com.smartdup.externalvalidation;

import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.config.DuplicateScoringProperties;

import java.util.Locale;

/**
 * Frozen, analysis-only configuration for the Phase 6.4.3 validation packet.
 *
 * <p>This record does not configure production. It is compared against the
 * live read-only properties so that packet generation fails if production no
 * longer matches the frozen evidence definition.</p>
 */
public record FrozenValidationConfig(
        String packetVersion,
        String protocolVersion,
        String embeddingModel,
        int embeddingDimensions,
        int topK,
        double minSimilarity,
        double embeddingWeight,
        double nameWeight,
        double emailWeight,
        double phoneWeight,
        double addressWeight,
        double highThreshold,
        double mediumThreshold,
        double decisionThreshold,
        double guardrailAddressThreshold,
        long samplingSeed,
        String datasetChecksum) {

    public static final String PACKET_VERSION = "6.4.3-packet-v1";
    public static final String PROTOCOL_VERSION = "6.4.3-protocol-v1";
    public static final String EMBEDDING_MODEL = "nomic-embed-text:latest";
    public static final String PRODUCTION_MODEL_BASE = "nomic-embed-text";
    public static final int EMBEDDING_DIMENSIONS = 768;
    public static final int TOP_K = 50;
    public static final double MIN_SIMILARITY = 0.50;
    public static final double EMBEDDING_WEIGHT = 0.60;
    public static final double NAME_WEIGHT = 0.15;
    public static final double EMAIL_WEIGHT = 0.10;
    public static final double PHONE_WEIGHT = 0.10;
    public static final double ADDRESS_WEIGHT = 0.05;
    public static final double HIGH_THRESHOLD = 0.85;
    public static final double MEDIUM_THRESHOLD = 0.70;
    public static final double DECISION_THRESHOLD = 0.70;
    public static final double GUARDRAIL_ADDRESS_THRESHOLD = 0.70;
    public static final long SAMPLING_SEED = 20261117L;
    public static final String DATASET_CHECKSUM =
            "01dd27538eac557374e4cc9d591ed700ecd7e4cf61e1363f58f4b77f3097dd52";

    public FrozenValidationConfig {
        if (embeddingDimensions <= 0 || topK <= 0 || topK > 50) {
            throw new IllegalArgumentException("invalid frozen topK or dimensions");
        }
        if (!Double.isFinite(decisionThreshold) || decisionThreshold != DECISION_THRESHOLD) {
            throw new IllegalArgumentException("frozen decision threshold must remain 0.70");
        }
    }

    public static FrozenValidationConfig production() {
        return new FrozenValidationConfig(
                PACKET_VERSION,
                PROTOCOL_VERSION,
                EMBEDDING_MODEL,
                EMBEDDING_DIMENSIONS,
                TOP_K,
                MIN_SIMILARITY,
                EMBEDDING_WEIGHT,
                NAME_WEIGHT,
                EMAIL_WEIGHT,
                PHONE_WEIGHT,
                ADDRESS_WEIGHT,
                HIGH_THRESHOLD,
                MEDIUM_THRESHOLD,
                DECISION_THRESHOLD,
                GUARDRAIL_ADDRESS_THRESHOLD,
                SAMPLING_SEED,
                DATASET_CHECKSUM);
    }

    /** Verifies that live production-readable configuration still matches the frozen values. */
    public void assertMatchesProduction(String configuredModel,
                                        int configuredDimensions,
                                        DuplicateScoringProperties scoring,
                                        DuplicatePersistenceProperties persistence) {
        if (!baseModel(configuredModel).equals(PRODUCTION_MODEL_BASE)) {
            throw new IllegalStateException("configured embedding model changed: " + configuredModel);
        }
        requireEqual("embedding dimensions", embeddingDimensions, configuredDimensions);
        requireEqual("topK", topK, persistence.topK());
        requireEqual("minSimilarity", minSimilarity, persistence.minSimilarity());
        requireEqual("decisionThreshold", decisionThreshold, persistence.decisionThreshold());
        requireEqual("embeddingWeight", embeddingWeight, scoring.embeddingWeight());
        requireEqual("nameWeight", nameWeight, scoring.nameWeight());
        requireEqual("emailWeight", emailWeight, scoring.emailWeight());
        requireEqual("phoneWeight", phoneWeight, scoring.phoneWeight());
        requireEqual("addressWeight", addressWeight, scoring.addressWeight());
        requireEqual("highThreshold", highThreshold, scoring.highThreshold());
        requireEqual("mediumThreshold", mediumThreshold, scoring.mediumThreshold());
    }

    public String configurationFingerprint() {
        return Sha256.hash(String.join("|",
                packetVersion,
                protocolVersion,
                embeddingModel,
                Integer.toString(embeddingDimensions),
                Integer.toString(topK),
                String.format(Locale.ROOT, "%.6f", minSimilarity),
                String.format(Locale.ROOT, "%.6f", embeddingWeight),
                String.format(Locale.ROOT, "%.6f", nameWeight),
                String.format(Locale.ROOT, "%.6f", emailWeight),
                String.format(Locale.ROOT, "%.6f", phoneWeight),
                String.format(Locale.ROOT, "%.6f", addressWeight),
                String.format(Locale.ROOT, "%.6f", highThreshold),
                String.format(Locale.ROOT, "%.6f", mediumThreshold),
                String.format(Locale.ROOT, "%.6f", decisionThreshold),
                String.format(Locale.ROOT, "%.6f", guardrailAddressThreshold),
                Long.toString(samplingSeed),
                datasetChecksum));
    }

    private static String baseModel(String configuredModel) {
        if (configuredModel == null) {
            return "";
        }
        int colon = configuredModel.indexOf(':');
        return colon < 0 ? configuredModel.trim() : configuredModel.substring(0, colon).trim();
    }

    private static void requireEqual(String name, double expected, double actual) {
        if (Math.abs(expected - actual) > 1e-9) {
            throw new IllegalStateException(name + " changed from frozen " + expected + " to " + actual);
        }
    }

    private static void requireEqual(String name, int expected, int actual) {
        if (expected != actual) {
            throw new IllegalStateException(name + " changed from frozen " + expected + " to " + actual);
        }
    }
}
