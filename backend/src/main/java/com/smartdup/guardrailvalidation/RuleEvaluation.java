package com.smartdup.guardrailvalidation;

/** A rule and its metrics on one evaluation population. */
public record RuleEvaluation(GuardrailRule rule, GuardrailMetrics metrics) {
}
