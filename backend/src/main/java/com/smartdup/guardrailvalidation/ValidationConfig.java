package com.smartdup.guardrailvalidation;

import java.util.List;

/** Read-only snapshot of the production settings used by the evaluation. */
public record ValidationConfig(String model,
                               int expectedDimensions,
                               double embeddingWeight,
                               double nameWeight,
                               double emailWeight,
                               double phoneWeight,
                               double addressWeight,
                               double highThreshold,
                               double mediumThreshold,
                               double productionDecisionThreshold,
                               int topK,
                               double minSimilarity,
                               double proposedAddressThreshold,
                               List<Double> addressGrid,
                               List<Long> negativeSeeds,
                               int negativeCountPerSeed) {
}
