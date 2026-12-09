package com.smartdup.service;

import com.smartdup.entity.Customer;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds the canonical text that is sent to the embedding model.
 *
 * <p>Normalisation is deliberately deterministic and null-safe so that the
 * SHA-256 content hash is stable across requests. The same customer therefore
 * produces the same canonical text (and the same embedding) until one of the
 * embedded fields actually changes.</p>
 */
@Component
public class TextRepresentationBuilder {

    /**
     * Canonical representation used as embedding input. Fields are emitted in a
     * fixed order and empty fields are omitted.
     */
    public String build(Customer customer) {
        if (customer == null) {
            throw new IllegalArgumentException("customer must not be null");
        }

        List<String> parts = new ArrayList<>(5);
        add(parts, "name", normalizeName(customer.getFullName()));
        add(parts, "email", normalizeEmail(customer.getEmail()));
        add(parts, "phone", normalizePhone(customer.getPhone()));
        add(parts, "address", normalizeAddress(customer.getAddress()));
        add(parts, "city", normalizeCity(customer.getCity()));
        return String.join("\n", parts);
    }

    public String normalizeName(String value) {
        return normalizeText(value);
    }

    public String normalizeEmail(String value) {
        return normalizeText(value);
    }

    /**
     * Keeps digits and a leading international {@code +}. Spaces, dashes,
     * parentheses and dots are removed so {@code 02 28 17 94 13} and
     * {@code 0228179413} hash identically.
     */
    public String normalizePhone(String value) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        boolean international = text.startsWith("+");
        String digits = text.replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return null;
        }
        return international ? "+" + digits : digits;
    }

    public String normalizeAddress(String value) {
        if (value == null) {
            return null;
        }
        // Commas and trailing punctuation are formatting noise in addresses.
        String withoutPunctuation = value.replace(',', ' ')
                .replace(';', ' ')
                .replace('.', ' ');
        return normalizeText(withoutPunctuation);
    }

    public String normalizeCity(String value) {
        return normalizeText(value);
    }

    private String normalizeText(String value) {
        String text = trimToNull(value);
        if (text == null) {
            return null;
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void add(List<String> parts, String label, String value) {
        if (value != null) {
            parts.add(label + ": " + value);
        }
    }
}
