package com.smartdup.calibration;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Deterministic calibration-only text embedding.
 *
 * <p>This is <strong>not</strong> {@code nomic-embed-text}. It builds a
 * 768-dimensional hashed bag-of-words + character-trigram vector from the
 * canonical customer text. The vector depends only on the record text, never
 * on the seed label or {@code original_id}, so it cannot encode the expected
 * answer.</p>
 *
 * <p>It exists because only customer 1 has a real production embedding. All
 * calibration output produced with this component must be labelled as
 * proxy-embedding calibration, not production model calibration.</p>
 */
@Component
public class ProxyEmbeddingService {

    public static final int DIMENSIONS = 768;
    private static final int CHAR_NGRAM_SIZE = 3;
    private static final float WORD_WEIGHT = 1.0f;
    private static final float NGRAM_WEIGHT = 0.5f;

    public float[] embed(String canonicalText) {
        float[] vector = new float[DIMENSIONS];
        if (canonicalText == null || canonicalText.isBlank()) {
            return vector;
        }

        String normalized = Normalizer.normalize(canonicalText, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
        if (normalized.isEmpty()) {
            return vector;
        }

        for (String word : normalized.split(" ")) {
            if (!word.isEmpty()) {
                addFeature(vector, "w:" + word, WORD_WEIGHT);
            }
        }

        String compact = normalized.replace(" ", "");
        for (int i = 0; i + CHAR_NGRAM_SIZE <= compact.length(); i++) {
            addFeature(vector, "c:" + compact.substring(i, i + CHAR_NGRAM_SIZE), NGRAM_WEIGHT);
        }

        double norm = 0.0;
        for (float value : vector) {
            norm += (double) value * value;
        }
        if (norm > 0.0) {
            double inverse = 1.0 / Math.sqrt(norm);
            for (int i = 0; i < vector.length; i++) {
                vector[i] = (float) (vector[i] * inverse);
            }
        }
        return vector;
    }

    /**
     * Cosine similarity clamped to {@code [0, 1]}, mirroring the production
     * embedding similarity convention.
     */
    public double similarity(float[] left, float[] right) {
        if (left == null || right == null || left.length != right.length) {
            return 0.0;
        }
        double dot = 0.0;
        double leftNorm = 0.0;
        double rightNorm = 0.0;
        for (int i = 0; i < left.length; i++) {
            dot += (double) left[i] * right[i];
            leftNorm += (double) left[i] * left[i];
            rightNorm += (double) right[i] * right[i];
        }
        if (leftNorm == 0.0 || rightNorm == 0.0) {
            return 0.0;
        }
        double cosine = dot / (Math.sqrt(leftNorm) * Math.sqrt(rightNorm));
        return Math.max(0.0, Math.min(1.0, cosine));
    }

    private static void addFeature(float[] vector, String feature, float weight) {
        int hash = feature.hashCode();
        int index = Math.floorMod(hash, DIMENSIONS);
        float sign = ((hash >>> 1) & 1) == 0 ? weight : -weight;
        vector[index] += sign;
    }
}
