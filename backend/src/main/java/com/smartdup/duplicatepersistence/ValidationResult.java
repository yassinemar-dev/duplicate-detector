package com.smartdup.duplicatepersistence;

import java.util.List;

/** Pair-level validation against the labelled relationships, for reporting only. */
public record ValidationResult(
        int expectedPositiveRelationships,
        int labelledPositiveRelationships,
        int predictedPairs,
        int truePositives,
        int falsePositives,
        int falseNegatives,
        int selfPairs,
        int invalidCustomerIds,
        int duplicatePairKeys,
        boolean acceptable,
        List<String> issues) {

    public ValidationResult {
        issues = List.copyOf(issues);
    }

    public double precision() {
        return predictedPairs == 0 ? 0.0 : (double) truePositives / predictedPairs;
    }

    public double recall() {
        return labelledPositiveRelationships == 0
                ? 0.0
                : (double) truePositives / labelledPositiveRelationships;
    }

    public double f1() {
        double precision = precision();
        double recall = recall();
        return precision + recall == 0.0 ? 0.0 : 2 * precision * recall / (precision + recall);
    }
}
