package com.smartdup.guardrailvalidation;

/** Shape of the full production candidate-retrieval evaluation population. */
public record CandidateUniverse(int sourceCustomers,
                                int rawCandidateRows,
                                int canonicalPairs,
                                int labelledPositives,
                                int labelledPositivesPresent) {
}
