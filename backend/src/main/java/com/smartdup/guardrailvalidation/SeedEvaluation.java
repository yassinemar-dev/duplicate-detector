package com.smartdup.guardrailvalidation;

/** Results for one deterministic negative-sampling seed. */
public record SeedEvaluation(long seed,
                             int positives,
                             int negatives,
                             RuleEvaluation currentRule,
                             RuleEvaluation guardrail) {
}
