package com.smartdup.duplicatepersistence;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure validation metrics. Ground truth is supplied by the caller and is used
 * only for evaluation; it never feeds the persistence decision.
 */
public final class DuplicateValidationEvaluator {

    private DuplicateValidationEvaluator() {
    }

    public static ValidationResult evaluate(
            Collection<QualifyingDuplicatePair> predictedPairs,
            Collection<DuplicatePairKey> labelledPairs,
            Set<Long> knownCustomerIds,
            int expectedPositiveRelationships) {

        Set<DuplicatePairKey> predictedKeys = new HashSet<>();
        int duplicatePairKeys = 0;
        int selfPairs = 0;
        int invalidCustomerIds = 0;

        for (QualifyingDuplicatePair pair : predictedPairs) {
            if (!predictedKeys.add(pair.pairKey())) {
                duplicatePairKeys++;
            }
            if (pair.sourceCustomerId() == pair.matchedCustomerId()) {
                selfPairs++;
            }
            if (!knownCustomerIds.contains(pair.sourceCustomerId())
                    || !knownCustomerIds.contains(pair.matchedCustomerId())) {
                invalidCustomerIds++;
            }
        }

        Set<DuplicatePairKey> labelledKeys = new HashSet<>(labelledPairs);
        int truePositives = 0;
        for (DuplicatePairKey key : predictedKeys) {
            if (labelledKeys.contains(key)) {
                truePositives++;
            }
        }
        int falsePositives = predictedKeys.size() - truePositives;
        int falseNegatives = labelledKeys.size() - truePositives;

        List<String> issues = new ArrayList<>();
        if (labelledKeys.size() != expectedPositiveRelationships) {
            issues.add("Expected " + expectedPositiveRelationships
                    + " labelled relationships but found " + labelledKeys.size());
        }
        if (falsePositives > 0) {
            issues.add(falsePositives + " predicted pair(s) are outside the labelled duplicate set");
        }
        if (selfPairs > 0) {
            issues.add(selfPairs + " self-pair(s) reached the decision output");
        }
        if (invalidCustomerIds > 0) {
            issues.add(invalidCustomerIds + " pair(s) reference an unknown customer");
        }
        if (duplicatePairKeys > 0) {
            issues.add(duplicatePairKeys + " duplicate pair key(s) reached the decision output");
        }

        return new ValidationResult(
                expectedPositiveRelationships,
                labelledKeys.size(),
                predictedKeys.size(),
                truePositives,
                falsePositives,
                falseNegatives,
                selfPairs,
                invalidCustomerIds,
                duplicatePairKeys,
                issues.isEmpty(),
                issues);
    }
}
