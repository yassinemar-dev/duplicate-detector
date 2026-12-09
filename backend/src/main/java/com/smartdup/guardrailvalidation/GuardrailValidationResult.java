package com.smartdup.guardrailvalidation;

import com.smartdup.calibration.EmbeddingCoverage;

import java.util.List;

/** Complete Phase 6.4.1 evidence bundle. */
public record GuardrailValidationResult(ValidationConfig config,
                                        EmbeddingCoverage embeddingCoverage,
                                        CandidateUniverse candidateUniverse,
                                        RuleEvaluation currentRule,
                                        RuleEvaluation proposedGuardrail,
                                        RuleEvaluation higherThreshold,
                                        List<RuleEvaluation> addressSweep,
                                        List<RuleEvaluation> ablations,
                                        SignalMeans signalMeans,
                                        List<SeedEvaluation> seedEvaluations,
                                        SeedStability seedStability,
                                        List<EdgeCase> edgeCases) {
}
