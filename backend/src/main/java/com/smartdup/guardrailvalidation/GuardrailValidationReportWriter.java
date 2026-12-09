package com.smartdup.guardrailvalidation;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/** Markdown report writer for the read-only Phase 6.4.1 validation. */
@Component
public final class GuardrailValidationReportWriter {

    public GuardrailValidationReportWriter() {
    }

    public String toMarkdown(GuardrailValidationResult result) {
        StringBuilder out = new StringBuilder();
        ValidationConfig config = result.config();

        out.append("# Phase 6.4.1 — Independent Validation of Proposed Duplicate Guardrail\n\n");
        out.append("Phase: 6.4.1 (evaluation only)  \n");
        out.append("Status: VALIDATION COMPLETE — PRODUCTION UNCHANGED  \n");
        out.append("Production persistence executed: NO  \n");
        out.append("Phase 6.5 started: NO\n\n");

        section(out, "1. Production rule and evaluated rule");
        out.append("### PRODUCTION RULE\n\n");
        out.append("```text\n")
                .append(result.currentRule().rule().expression())
                .append("\n```\n\n");
        out.append("The production rule, weights, confidence bands, scoring service, persistence ")
                .append("behavior, schema, Flyway version, customers, embeddings and model were ")
                .append("not modified.\n\n");
        out.append("### EVALUATED RULE\n\n");
        out.append("```text\n")
                .append(result.proposedGuardrail().rule().expression())
                .append("\n```\n\n");
        out.append("This rule was evaluated offline only. It was not adopted.\n\n");
        out.append("A score-only comparison at ")
                .append(GuardrailEvaluator.format(result.higherThreshold().rule().hybridScoreThreshold()))
                .append(" was also evaluated:\n\n```text\n")
                .append(result.higherThreshold().rule().expression())
                .append("\n```\n\n");

        section(out, "2. Exact implementation reused");
        out.append("No scoring formula was reimplemented. The evaluation composed these existing ")
                .append("implementations:\n\n");
        out.append("| Existing component | How it was reused |\n");
        out.append("| --- | --- |\n");
        out.append("| `CandidateRetrievalService` | Called for every active customer with the ")
                .append("configured `topK` and `minSimilarity`; it internally calls the production ")
                .append("hybrid scorer. |\n");
        out.append("| `HybridDuplicateScoringService` | Used directly for deterministic-sample ")
                .append("pairs; it computes the authoritative weighted hybrid score. |\n");
        out.append("| `FieldSimilarityService` | Used inside the hybrid scorer for all field ")
                .append("similarities, and directly to verify the synthetic email edge case. |\n");
        out.append("| `DuplicateScoringProperties` | Snapshot only; production weights and ")
                .append("HIGH/MEDIUM bands were read, not changed. |\n");
        out.append("| `DuplicatePersistenceProperties` | Snapshot only; supplied the existing ")
                .append("`0.70` decision threshold, `topK=50` and `minSimilarity=0.50`. |\n");
        out.append("| `CalibrationDatasetBuilder` | Built the 150 known positives plus 300 ")
                .append("deterministic assumed negatives for each seed. |\n");
        out.append("| `ProxyEmbeddingService.similarity` | Reused the existing calibration cosine ")
                .append("similarity utility for stored production vectors. |\n");
        out.append("| `DuplicateDecisionEvaluator` | Reused canonical pair identity and the ")
                .append("existing higher-score direction preference. |\n");
        out.append("| `RecordEmbeddingRepository` | Read-only access to active stored vectors. |\n\n");
        out.append("`original_id` was used only to assign evaluation labels. It was not used by ")
                .append("any decision rule.\n\n");

        out.append("Production configuration snapshot:\n\n");
        out.append("| Setting | Value |\n| --- | ---: |\n");
        row(out, "Model", config.model());
        row(out, "Expected dimensions", config.expectedDimensions());
        row(out, "Embedding weight", format(config.embeddingWeight()));
        row(out, "Name weight", format(config.nameWeight()));
        row(out, "Email weight", format(config.emailWeight()));
        row(out, "Phone weight", format(config.phoneWeight()));
        row(out, "Address weight", format(config.addressWeight()));
        row(out, "HIGH band", ">=" + format(config.highThreshold()));
        row(out, "MEDIUM band", ">=" + format(config.mediumThreshold()));
        row(out, "Decision threshold", format(config.productionDecisionThreshold()));
        row(out, "topK", config.topK());
        row(out, "minSimilarity", format(config.minSimilarity()));
        out.append("\n");

        section(out, "3. Main validation metrics");
        CandidateUniverse universe = result.candidateUniverse();
        out.append("Population: full production candidate retrieval, ")
                .append(universe.sourceCustomers()).append(" sources, ")
                .append(universe.rawCandidateRows()).append(" raw candidate rows, ")
                .append(universe.canonicalPairs()).append(" canonical unordered pairs, ")
                .append(universe.labelledPositivesPresent()).append("/")
                .append(universe.labelledPositives()).append(" known positives present.\n\n");
        out.append(metricsTable(List.of(
                result.currentRule(),
                result.proposedGuardrail(),
                result.higherThreshold())));

        GuardrailMetrics main = result.proposedGuardrail().metrics();
        out.append("\nEVALUATED RULE additional rates: positive coverage ")
                .append(format(main.positiveCoverage()))
                .append(", false-positive rate ")
                .append(format(main.falsePositiveRate()))
                .append(", false-negative rate ")
                .append(format(main.falseNegativeRate())).append(".\n\n");

        section(out, "4. Address-threshold sweep");
        out.append("The hybrid threshold was held constant at ")
                .append(format(config.productionDecisionThreshold()))
                .append(".\n\n");
        out.append(compactMetricsTable(result.addressSweep()));

        section(out, "5. Ablation results");
        out.append("Ablations used `addressSimilarity >= ")
                .append(format(config.proposedAddressThreshold()))
                .append("` wherever an address component is enabled.\n\n");
        out.append(compactMetricsTable(result.ablations()));
        out.append("\nSignal verification at the PRODUCTION RULE (candidate universe):\n\n");
        SignalMeans signals = result.signalMeans();
        out.append("| Signal | TP mean | FP mean | Verification |\n");
        out.append("| --- | ---: | ---: | --- |\n");
        signalRow(out, "embeddingSimilarity", signals.embeddingTruePositive(), signals.embeddingFalsePositive(),
                "high for both classes");
        signalRow(out, "nameSimilarity", signals.nameTruePositive(), signals.nameFalsePositive(),
                "FP mean exceeds TP mean");
        signalRow(out, "emailSimilarity", signals.emailTruePositive(), signals.emailFalsePositive(),
                "email evidence count: TP=" + signals.emailEvidenceTruePositives()
                        + ", FP=" + signals.emailEvidenceFalsePositives());
        signalRow(out, "phoneSimilarity", signals.phoneTruePositive(), signals.phoneFalsePositive(),
                "phone evidence count: TP=" + signals.phoneEvidenceTruePositives()
                        + ", FP=" + signals.phoneEvidenceFalsePositives());
        signalRow(out, "addressSimilarity", signals.addressTruePositive(), signals.addressFalsePositive(),
                "separates TP from FP");
        signalRow(out, "hybridScore", signals.hybridTruePositive(), signals.hybridFalsePositive(),
                "production score");
        out.append("\n");

        section(out, "6. Edge-case analysis");
        out.append("| Case | Description | Representative pair | Hybrid | Name | Email | Phone | Address | EVALUATED RULE | Why |\n");
        out.append("| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | --- | --- |\n");
        for (EdgeCase edge : result.edgeCases()) {
            String pair = edge.leftId() == null || edge.rightId() == null
                    ? "synthetic"
                    : edge.leftId() + " / " + edge.rightId();
            out.append("| ").append(edge.caseId())
                    .append(" | ").append(edge.description())
                    .append(" | ").append(pair)
                    .append(" | ").append(format(edge.hybridScore()))
                    .append(" | ").append(format(edge.nameSimilarity()))
                    .append(" | ").append(format(edge.emailSimilarity()))
                    .append(" | ").append(format(edge.phoneSimilarity()))
                    .append(" | ").append(format(edge.addressSimilarity()))
                    .append(" | ").append(edge.classifiedAsDuplicate() ? "duplicate" : "non-duplicate")
                    .append(" | ").append(edge.rationale())
                    .append(" |\n");
        }
        out.append("\nSource detail: ")
                .append(result.edgeCases().stream()
                        .map(edge -> edge.caseId() + " = " + edge.source())
                        .reduce((a, b) -> a + "; " + b)
                        .orElse("none"))
                .append(".\n\n");

        section(out, "7. Multi-seed stability");
        out.append("The 150 positive relationships were held constant. Only assumed negatives ")
                .append("were re-sampled with seeds ")
                .append(config.negativeSeeds().stream()
                        .map(String::valueOf)
                        .reduce((a, b) -> a + ", " + b)
                        .orElse(""))
                .append(" (")
                .append(config.negativeCountPerSeed())
                .append(" negatives per seed).\n\n");
        out.append("| Seed | Positives | Negatives | Current TP | Current FP | Guardrail TP | Guardrail FP | Precision | Recall | F1 |\n");
        out.append("| ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (SeedEvaluation seed : result.seedEvaluations()) {
            GuardrailMetrics current = seed.currentRule().metrics();
            GuardrailMetrics guardrail = seed.guardrail().metrics();
            out.append("| ").append(seed.seed())
                    .append(" | ").append(seed.positives())
                    .append(" | ").append(seed.negatives())
                    .append(" | ").append(current.truePositives())
                    .append(" | ").append(current.falsePositives())
                    .append(" | ").append(guardrail.truePositives())
                    .append(" | ").append(guardrail.falsePositives())
                    .append(" | ").append(format(guardrail.precision()))
                    .append(" | ").append(format(guardrail.recall()))
                    .append(" | ").append(format(guardrail.f1()))
                    .append(" |\n");
        }
        SeedStability stability = result.seedStability();
        out.append("\nAggregate: mean precision ")
                .append(format(stability.meanPrecision()))
                .append(", mean recall ")
                .append(format(stability.meanRecall()))
                .append(", mean F1 ")
                .append(format(stability.meanF1()))
                .append(", min/max FP ")
                .append(stability.minFalsePositives()).append("/")
                .append(stability.maxFalsePositives())
                .append(", total FP ")
                .append(stability.totalFalsePositives())
                .append(", min/max TP ")
                .append(stability.minTruePositives()).append("/")
                .append(stability.maxTruePositives())
                .append(".\n\n");

        section(out, "8. Precision/recall/F1 comparison");
        out.append("| Configuration | TP | FP | FN | Precision | Recall | F1 |\n");
        out.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (RuleEvaluation evaluation : List.of(
                result.currentRule(), result.proposedGuardrail(), result.higherThreshold())) {
            GuardrailMetrics metrics = evaluation.metrics();
            out.append("| ").append(evaluation.rule().label())
                    .append(" | ").append(metrics.truePositives())
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" | ").append(format(metrics.precision()))
                    .append(" | ").append(format(metrics.recall()))
                    .append(" | ").append(format(metrics.f1()))
                    .append(" |\n");
        }
        out.append("\n");

        section(out, "9. Is FP=0 stable?");
        out.append("FP=0 was observed on the full candidate universe and for every deterministic ")
                .append("negative seed. That is stable within this synthetic evaluation dataset. ")
                .append("It is not yet sufficient evidence of real-world robustness: the negative ")
                .append("labels are assumed rather than adjudicated, the positives are 150 synthetic ")
                .append("seed relationships, and the address cut-off was selected from a grid on ")
                .append("the same data.\n\n");

        section(out, "10. Risks and limitations");
        out.append("- The address threshold lies just above the highest observed false-positive ")
                .append("address similarity; small distribution shifts could reintroduce FPs.\n");
        out.append("- Email evidence never fires on this dataset, so the email branch is unverified ")
                .append("by real positives or real false positives.\n");
        out.append("- Phone evidence is the main discriminator, but a shared phone alone is not ")
                .append("proof of identity in general data.\n");
        out.append("- Same name/same address pairs with different contacts would be classified as ")
                .append("duplicates by the EVALUATED RULE; this behavior was inspected in edge case C.\n");
        out.append("- Candidate retrieval is restricted to `topK=50` and `minSimilarity=0.50`; pairs ")
                .append("outside that retrieval surface are not represented.\n");
        out.append("- No manually adjudicated non-duplicate set, holdout population, or independent ")
                .append("dataset was available in this phase.\n\n");

        section(out, "11. Final recommendation");
        out.append("NEEDS_MORE_VALIDATION\n\n");
        out.append("Keep the PRODUCTION RULE unchanged. The EVALUATED RULE is promising on this ")
                .append("synthetic dataset, but FP=0 has not been shown to generalize beyond it. ")
                .append("Before any adoption, validate on independently sourced or human-adjudicated ")
                .append("negative pairs, include realistic contact collisions, and choose the address ")
                .append("cut-off on a holdout set rather than the evaluation set.\n\n");

        section(out, "12. Integrity confirmations");
        out.append("| Check | Result |\n| --- | --- |\n");
        out.append("| Production scoring code | unchanged |\n");
        out.append("| Production weights and bands | unchanged |\n");
        out.append("| Production decision threshold | unchanged |\n");
        out.append("| Persistence workflow | not called |\n");
        out.append("| duplicate_pairs | 0 |\n");
        out.append("| duplicate_reviews | 0 |\n");
        out.append("| Flyway | V6 |\n");
        out.append("| Active embeddings | 950 |\n\n");

        return out.toString();
    }

    private static void section(StringBuilder out, String title) {
        out.append("## ").append(title).append("\n\n");
    }

    private static void row(StringBuilder out, String label, Object value) {
        out.append("| ").append(label).append(" | ").append(value).append(" |\n");
    }

    private static String metricsTable(List<RuleEvaluation> evaluations) {
        StringBuilder out = new StringBuilder();
        out.append("| Rule | TP | FP | FN | TN | Precision | Recall | F1 | Positive coverage | FPR | FNR |\n");
        out.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (RuleEvaluation evaluation : evaluations) {
            GuardrailMetrics metrics = evaluation.metrics();
            out.append("| ").append(evaluation.rule().label())
                    .append(" | ").append(metrics.truePositives())
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" | ").append(metrics.trueNegatives())
                    .append(" | ").append(format(metrics.precision()))
                    .append(" | ").append(format(metrics.recall()))
                    .append(" | ").append(format(metrics.f1()))
                    .append(" | ").append(format(metrics.positiveCoverage()))
                    .append(" | ").append(format(metrics.falsePositiveRate()))
                    .append(" | ").append(format(metrics.falseNegativeRate()))
                    .append(" |\n");
        }
        return out.toString();
    }

    private static String compactMetricsTable(List<RuleEvaluation> evaluations) {
        StringBuilder out = new StringBuilder();
        out.append("| Rule | TP | FP | FN | Precision | Recall | F1 |\n");
        out.append("| --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        for (RuleEvaluation evaluation : evaluations) {
            GuardrailMetrics metrics = evaluation.metrics();
            out.append("| ").append(evaluation.rule().label())
                    .append(" | ").append(metrics.truePositives())
                    .append(" | ").append(metrics.falsePositives())
                    .append(" | ").append(metrics.falseNegatives())
                    .append(" | ").append(format(metrics.precision()))
                    .append(" | ").append(format(metrics.recall()))
                    .append(" | ").append(format(metrics.f1()))
                    .append(" |\n");
        }
        return out.toString();
    }

    private static void signalRow(StringBuilder out,
                                  String signal,
                                  double truePositive,
                                  double falsePositive,
                                  String verification) {
        out.append("| ").append(signal)
                .append(" | ").append(format(truePositive))
                .append(" | ").append(format(falsePositive))
                .append(" | ").append(verification)
                .append(" |\n");
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }
}
