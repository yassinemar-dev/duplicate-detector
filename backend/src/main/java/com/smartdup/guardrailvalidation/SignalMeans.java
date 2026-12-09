package com.smartdup.guardrailvalidation;

/**
 * Signal verification at the production rule. It checks, rather than assumes,
 * the earlier findings about name, email, phone and address signals.
 */
public record SignalMeans(double embeddingTruePositive,
                          double embeddingFalsePositive,
                          double nameTruePositive,
                          double nameFalsePositive,
                          double emailTruePositive,
                          double emailFalsePositive,
                          double phoneTruePositive,
                          double phoneFalsePositive,
                          double addressTruePositive,
                          double addressFalsePositive,
                          double hybridTruePositive,
                          double hybridFalsePositive,
                          long emailEvidenceTruePositives,
                          long emailEvidenceFalsePositives,
                          long phoneEvidenceTruePositives,
                          long phoneEvidenceFalsePositives) {
}
