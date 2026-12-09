package com.smartdup.service;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Deterministic, null-safe field similarity for hybrid duplicate scoring.
 *
 * <p>Every method returns a value in {@code [0, 1]}, where {@code 1} means an
 * exact normalized match. A missing or blank value on either side returns
 * {@code 0.0}; absent data is treated as no evidence, never as a match.</p>
 *
 * <p>Normalization is intentionally separate from
 * {@link TextRepresentationBuilder}: embedding content hashes must stay stable,
 * so scoring normalization must not change the text sent to the model.</p>
 */
@Component
public class FieldSimilarityService {

    /**
     * Fuzzy name similarity based on normalized Levenshtein distance.
     * Case, accents, punctuation noise and repeated whitespace are normalized
     * first; meaningful letters are preserved.
     */
    public double nameSimilarity(String left, String right) {
        return textSimilarity(normalizeText(left), normalizeText(right));
    }

    /**
     * Email is a strong deterministic signal. It is compared exactly after
     * trimming, Unicode normalization and lower-casing. No fuzzy matching is
     * applied, because small email changes usually indicate different people.
     */
    public double emailSimilarity(String left, String right) {
        String a = normalizeEmail(left);
        String b = normalizeEmail(right);
        if (a == null || b == null) {
            return 0.0;
        }
        return a.equals(b) ? 1.0 : 0.0;
    }

    /**
     * Phone comparison after formatting and country-prefix normalization.
     * Only exact normalized equality scores {@code 1.0}.
     */
    public double phoneSimilarity(String left, String right) {
        String a = canonicalPhone(left);
        String b = canonicalPhone(right);
        if (a == null || b == null) {
            return 0.0;
        }
        return a.equals(b) ? 1.0 : 0.0;
    }

    /**
     * Fuzzy address similarity. Commas, semicolons, punctuation and whitespace
     * are normalized before the same normalized Levenshtein comparison used for
     * names.
     */
    public double addressSimilarity(String left, String right) {
        return textSimilarity(normalizeText(left), normalizeText(right));
    }

    private double textSimilarity(String left, String right) {
        if (left == null || right == null) {
            return 0.0;
        }
        if (left.equals(right)) {
            return 1.0;
        }
        int[] a = left.codePoints().toArray();
        int[] b = right.codePoints().toArray();
        int maxLength = Math.max(a.length, b.length);
        if (maxLength == 0) {
            return 0.0;
        }
        int distance = levenshtein(a, b);
        return clamp01(1.0 - ((double) distance / maxLength));
    }

    /**
     * Unicode NFKC, lower-case, punctuation-to-space and whitespace collapsing.
     * Letters (including accents) and digits are preserved.
     */
    private String normalizeText(String value) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String normalizeEmail(String value) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
        return normalized.isEmpty() ? null : normalized;
    }

    /**
     * Canonical phone rules:
     * <ul>
     *   <li>Formatting (spaces, hyphens, parentheses, dots) is removed.</li>
     *   <li>{@code +212...} and {@code 00212...} keep the {@code +212} prefix.</li>
     *   <li>A Moroccan national number {@code 0XXXXXXXXX} becomes
     *       {@code +212XXXXXXXXX}. This documented default is what makes
     *       {@code +212612345678} and {@code 0612345678} comparable.</li>
     *   <li>Other international numbers keep their {@code +<country><number>}
     *       form; bare national numbers without a recognized prefix are not
     *       guessed.</li>
     * </ul>
     */
    private String canonicalPhone(String value) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        boolean explicitInternational = text.startsWith("+") || text.startsWith("00");
        String digits = text.replaceAll("\\D", "");
        if (digits.startsWith("00")) {
            digits = digits.substring(2);
        }
        if (digits.isEmpty()) {
            return null;
        }
        if (explicitInternational) {
            return "+" + digits;
        }
        if (digits.startsWith("212") && digits.length() == 12) {
            return "+" + digits;
        }
        if (digits.startsWith("0") && digits.length() == 10) {
            return "+212" + digits.substring(1);
        }
        return digits;
    }

    private static int levenshtein(int[] left, int[] right) {
        if (left.length < right.length) {
            int[] swap = left;
            left = right;
            right = swap;
        }
        int[] previous = new int[right.length + 1];
        int[] current = new int[right.length + 1];
        for (int j = 0; j <= right.length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length; i++) {
            current[0] = i;
            for (int j = 1; j <= right.length; j++) {
                int cost = left[i - 1] == right[j - 1] ? 0 : 1;
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length];
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
