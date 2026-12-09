package com.smartdup.guardrailvalidation;

/** One explicitly inspected guardrail edge case. */
public record EdgeCase(String caseId,
                       String description,
                       String source,
                       Long leftId,
                       Long rightId,
                       Boolean knownRelationship,
                       double hybridScore,
                       double embeddingSimilarity,
                       double nameSimilarity,
                       double emailSimilarity,
                       double phoneSimilarity,
                       double addressSimilarity,
                       boolean classifiedAsDuplicate,
                       String rationale) {
}
