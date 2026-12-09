package com.smartdup.calibration;

import com.smartdup.entity.Customer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Builds a reproducible calibration dataset from the existing seed labels.
 *
 * <p>Positive pairs are exactly the 150 {@code duplicate -> original}
 * relationships encoded by {@code is_seed_duplicate = true} and
 * {@code original_id}. Negative pairs are sampled uniformly from the full
 * customer population with rejection rules:</p>
 *
 * <ul>
 *   <li>no self-pairs;</li>
 *   <li>the two customers must not belong to the same known identity (a
 *       duplicate and its original, or two duplicates of the same original);</li>
 *   <li>known positive pairs are excluded in either direction;</li>
 *   <li>each sampled pair is unique;</li>
 *   <li>a fixed seed makes the sample reproducible.</li>
 * </ul>
 *
 * <p>Negatives are <strong>assumed</strong> negatives derived from different
 * known identities, not manually adjudicated non-duplicates.</p>
 */
@Component
public class CalibrationDatasetBuilder {

    public static final int DEFAULT_NEGATIVE_COUNT = 300;
    public static final long DEFAULT_SEED = 42L;

    public CalibrationDataset build(List<Customer> customers, int negativeCount, long seed) {
        if (customers == null || customers.isEmpty()) {
            throw new IllegalArgumentException("customers must not be empty");
        }
        if (negativeCount < 0) {
            throw new IllegalArgumentException("negativeCount must be non-negative");
        }

        List<Customer> sorted = customers.stream()
                .filter(Objects::nonNull)
                .filter(customer -> customer.getId() != null)
                .sorted(Comparator.comparing(Customer::getId))
                .toList();
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("customers must contain persisted rows");
        }

        Map<Long, Customer> byId = new HashMap<>();
        for (Customer customer : sorted) {
            if (byId.put(customer.getId(), customer) != null) {
                throw new IllegalArgumentException("duplicate customer id " + customer.getId());
            }
        }

        List<CalibrationPair> positives = new ArrayList<>();
        Set<String> positiveKeys = new HashSet<>();
        for (Customer customer : sorted) {
            if (!customer.isSeedDuplicate()) {
                continue;
            }
            Long originalId = customer.getOriginalId();
            if (originalId == null) {
                throw new IllegalArgumentException(
                        "seed duplicate " + customer.getId() + " has no original_id");
            }
            Customer original = byId.get(originalId);
            if (original == null) {
                throw new IllegalArgumentException(
                        "seed duplicate " + customer.getId()
                                + " references missing original_id " + originalId);
            }
            if (originalId.equals(customer.getId())) {
                throw new IllegalArgumentException(
                        "seed duplicate " + customer.getId() + " references itself");
            }
            CalibrationPair pair = new CalibrationPair(customer, original, true);
            positives.add(pair);
            positiveKeys.add(pair.pairKey());
        }
        positives.sort(Comparator.comparingLong(CalibrationPair::leftId)
                .thenComparingLong(CalibrationPair::rightId));

        Random random = new Random(seed);
        List<CalibrationPair> negatives = new ArrayList<>(negativeCount);
        Set<String> sampledKeys = new HashSet<>();
        int maxAttempts = Math.max(1_000, negativeCount * 500);
        int attempts = 0;

        while (negatives.size() < negativeCount && attempts < maxAttempts) {
            attempts++;
            Customer first = sorted.get(random.nextInt(sorted.size()));
            Customer second = sorted.get(random.nextInt(sorted.size()));
            if (first.getId().equals(second.getId())) {
                continue;
            }
            if (identityKey(first) == identityKey(second)) {
                continue;
            }

            if (first.getId() > second.getId()) {
                Customer swap = first;
                first = second;
                second = swap;
            }

            String key = CalibrationPair.key(first.getId(), second.getId());
            if (positiveKeys.contains(key) || !sampledKeys.add(key)) {
                continue;
            }
            negatives.add(new CalibrationPair(first, second, false));
        }

        if (negatives.size() < negativeCount) {
            throw new IllegalStateException(
                    "could not sample " + negativeCount + " negative pairs after "
                            + attempts + " attempts; sampled " + negatives.size());
        }
        negatives.sort(Comparator.comparingLong(CalibrationPair::leftId)
                .thenComparingLong(CalibrationPair::rightId));

        return new CalibrationDataset(positives, negatives, seed);
    }

    /**
     * Known identity of a customer: the original id for seed duplicates,
     * otherwise the customer's own id. Pairs with the same key are excluded
     * from the negative sample.
     */
    long identityKey(Customer customer) {
        if (customer.isSeedDuplicate() && customer.getOriginalId() != null) {
            return customer.getOriginalId();
        }
        return customer.getId();
    }
}
