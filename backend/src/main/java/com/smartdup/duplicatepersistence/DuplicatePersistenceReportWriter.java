package com.smartdup.duplicatepersistence;

import org.springframework.stereotype.Component;

import java.util.Locale;

/** Renders the Phase 6.4 dry-run and persistence results as Markdown. */
@Component
public class DuplicatePersistenceReportWriter {

    public String toMarkdown(DuplicatePersistenceResult dryRun,
                             DuplicatePersistenceResult persistence) {
        if (dryRun == null) {
            throw new IllegalArgumentException("dryRun must not be null");
        }
        if (dryRun.mode() != DuplicatePersistenceResult.Mode.DRY_RUN) {
            throw new IllegalArgumentException("first result must be a dry-run result");
        }
        if (persistence != null && persistence.mode() != DuplicatePersistenceResult.Mode.PERSIST) {
            throw new IllegalArgumentException("second result must be a persistence result");
        }

        StringBuilder out = new StringBuilder();
        out.append("# Phase 6.4 — Duplicate Decision & Persistence\n\n");
        out.append("Phase: 6.4  \n");
        out.append("Status: ").append(persistence == null ? "DRY_RUN_ONLY" : "COMPLETE").append("  \n");
        out.append("Execution mode: ")
                .append(persistence == null ? "dry-run" : "dry-run then controlled persist")
                .append("\n\n");

        appendConfig(out, dryRun.config());
        appendDryRun(out, dryRun);
        appendValidation(out, dryRun.validation());
        appendPairs(out, dryRun.qualifyingPairs());
        appendDatabase(out, dryRun.database(), dryRun.integrity());
        if (persistence != null) {
            appendPersistence(out, persistence);
            appendDatabase(out, persistence.database(), persistence.integrity());
        }
        appendBoundaries(out);
        appendSignoff(out, persistence);

        return out.toString();
    }

    private static void appendConfig(StringBuilder out, DuplicateDecisionResult.Config config) {
        out.append("## Decision configuration\n\n");
        out.append("| Setting | Value |\n| --- | ---: |\n");
        out.append("| Model | ").append(config.model()).append(" |\n");
        out.append("| Embedding weight | ").append(fmt(config.embeddingWeight())).append(" |\n");
        out.append("| Name weight | ").append(fmt(config.nameWeight())).append(" |\n");
        out.append("| Email weight | ").append(fmt(config.emailWeight())).append(" |\n");
        out.append("| Phone weight | ").append(fmt(config.phoneWeight())).append(" |\n");
        out.append("| Address weight | ").append(fmt(config.addressWeight())).append(" |\n");
        out.append("| HIGH confidence band (>=, unchanged) | ")
                .append(fmt(config.highThreshold())).append(" |\n");
        out.append("| MEDIUM confidence band (>=, unchanged) | ")
                .append(fmt(config.mediumThreshold())).append(" |\n");
        out.append("| Explicit persistence decision threshold (>=) | ")
                .append(fmt(config.decisionThreshold())).append(" |\n");
        out.append("| Candidate topK | ").append(config.topK()).append(" |\n");
        out.append("| Candidate minSimilarity | ")
                .append(fmt(config.minSimilarity())).append(" |\n\n");
        out.append("The persistence threshold is a separate explicit setting. The HIGH and MEDIUM values "
                + "remain confidence classification bands and were not changed or reinterpreted.\n\n");
    }

    private static void appendDryRun(StringBuilder out, DuplicatePersistenceResult dryRun) {
        out.append("## Dry-run result\n\n");
        out.append("| Metric | Value |\n| --- | ---: |\n");
        out.append("| Customers with active configured embedding | ")
                .append(dryRun.evaluatedCustomers()).append(" |\n");
        out.append("| Qualifying unordered pairs | ")
                .append(dryRun.qualifyingPairs().size()).append(" |\n");
        out.append("| Rows persisted during dry-run | 0 |\n\n");
    }

    private static void appendValidation(StringBuilder out, ValidationResult validation) {
        out.append("## Validation against labelled relationships\n\n");
        out.append("| Metric | Value |\n| --- | ---: |\n");
        out.append("| Expected labelled relationships | ")
                .append(validation.expectedPositiveRelationships()).append(" |\n");
        out.append("| Loaded labelled relationships | ")
                .append(validation.labelledPositiveRelationships()).append(" |\n");
        out.append("| Predicted unordered pairs | ")
                .append(validation.predictedPairs()).append(" |\n");
        out.append("| TP | ").append(validation.truePositives()).append(" |\n");
        out.append("| FP | ").append(validation.falsePositives()).append(" |\n");
        out.append("| FN | ").append(validation.falseNegatives()).append(" |\n");
        out.append("| Precision | ").append(fmt(validation.precision())).append(" |\n");
        out.append("| Recall | ").append(fmt(validation.recall())).append(" |\n");
        out.append("| F1 | ").append(fmt(validation.f1())).append(" |\n");
        out.append("| Self-pairs | ").append(validation.selfPairs()).append(" |\n");
        out.append("| Invalid customer IDs | ").append(validation.invalidCustomerIds()).append(" |\n");
        out.append("| Duplicate pair keys | ").append(validation.duplicatePairKeys()).append(" |\n");
        out.append("| Acceptable for controlled persistence | ")
                .append(validation.acceptable() ? "YES" : "NO").append(" |\n\n");

        if (!validation.issues().isEmpty()) {
            out.append("Validation issues:\n\n");
            for (String issue : validation.issues()) {
                out.append("- ").append(issue).append('\n');
            }
            out.append('\n');
        }
        out.append("Ground truth is used only for this validation. FN reflects the explicit decision "
                + "threshold and is reported, not silently optimized away. A dry-run with FP, self-pairs, "
                + "invalid customer IDs, duplicate keys or a missing/incomplete labelled set blocks "
                + "persistence.\n\n");
    }

    private static void appendPairs(StringBuilder out, java.util.List<QualifyingDuplicatePair> pairs) {
        out.append("## Scored pair decisions\n\n");
        out.append("Every persisted score is the hybrid score. Component scores are the current "
                + "production field/embedding signals from the same candidate response, so each pair "
                + "is explainable without adding columns.\n\n");
        out.append("| Canonical pair | Discovery source -> matched | Hybrid | Confidence | Embedding | Name | Email | Phone | Address |\n");
        out.append("| --- | --- | ---: | --- | ---: | ---: | ---: | ---: | ---: |\n");
        for (QualifyingDuplicatePair pair : pairs) {
            out.append('|').append(pair.pairKey().firstCustomerId())
                    .append(", ").append(pair.pairKey().secondCustomerId())
                    .append(" | ").append(pair.sourceCustomerId())
                    .append(" -> ").append(pair.matchedCustomerId())
                    .append(" | ").append(six(pair.hybridScore()))
                    .append(" | ").append(pair.confidence())
                    .append(" | ").append(six(pair.embeddingSimilarity()))
                    .append(" | ").append(six(pair.nameSimilarity()))
                    .append(" | ").append(six(pair.emailSimilarity()))
                    .append(" | ").append(six(pair.phoneSimilarity()))
                    .append(" | ").append(six(pair.addressSimilarity()))
                    .append(" |\n");
        }
        out.append('\n');
    }

    private static void appendDatabase(StringBuilder out,
                                       DuplicatePersistenceResult.DatabaseContext context,
                                       DatabaseIntegrity integrity) {
        out.append("## Database state and integrity\n\n");
        out.append("| Check | Value |\n| --- | ---: |\n");
        out.append("| Customers | ").append(context.customers()).append(" |\n");
        out.append("| Active embeddings | ").append(context.activeEmbeddings()).append(" |\n");
        out.append("| Customers missing active embedding | ")
                .append(context.missingEmbeddings()).append(" |\n");
        out.append("| Total embedding rows | ").append(context.totalEmbeddingRows()).append(" |\n");
        out.append("| duplicate_pairs | ").append(context.duplicatePairs()).append(" |\n");
        out.append("| duplicate_reviews | ").append(context.duplicateReviews()).append(" |\n");
        out.append("| Flyway version | V").append(context.flywayVersion()).append(" |\n");
        out.append("| Total customer pairs | ").append(integrity.totalCustomerPairs()).append(" |\n");
        out.append("| Distinct unordered customer pairs | ")
                .append(integrity.distinctUnorderedCustomerPairs()).append(" |\n");
        out.append("| Self-pairs | ").append(integrity.selfPairs()).append(" |\n");
        out.append("| Reversed duplicates | ").append(integrity.reversedDuplicates()).append(" |\n");
        out.append("| Invalid customer IDs | ").append(integrity.invalidCustomerIds()).append(" |\n");
        out.append("| Invalid scores | ").append(integrity.invalidScores()).append(" |\n");
        out.append("| Non-PENDING pairs | ").append(integrity.nonPendingPairs()).append(" |\n");
        out.append("| Integrity clean | ").append(integrity.clean() ? "YES" : "NO").append(" |\n\n");
    }

    private static void appendPersistence(StringBuilder out, DuplicatePersistenceResult persistence) {
        out.append("## Controlled persistence execution\n\n");
        out.append("| Metric | Value |\n| --- | ---: |\n");
        out.append("| Qualifying pairs | ").append(persistence.qualifyingPairs().size()).append(" |\n");
        out.append("| New rows persisted | ").append(persistence.persistedPairs()).append(" |\n");
        out.append("| Existing canonical/reversed pairs skipped | ")
                .append(persistence.skippedExistingPairs()).append(" |\n");
        out.append("| Validation acceptable | ")
                .append(persistence.validation().acceptable() ? "YES" : "NO").append(" |\n\n");
    }

    private static void appendBoundaries(StringBuilder out) {
        out.append("## Boundaries\n\n");
        out.append("- No merge logic was implemented.\n");
        out.append("- No review/approval workflow or review row was implemented.\n");
        out.append("- No frontend, customer or embedding change was made.\n");
        out.append("- No Flyway migration was created or changed.\n");
        out.append("- No Ollama call was made and no embedding was regenerated.\n");
        out.append("- `original_id` was used for validation metrics only, never as a production "
                + "decision source.\n\n");
    }

    private static void appendSignoff(StringBuilder out, DuplicatePersistenceResult persistence) {
        int persisted = persistence == null ? 0 : persistence.persistedPairs();
        out.append("## Phase 6.4 sign-off\n\n");
        out.append("Phase: 6.4  \n");
        out.append("Status: ").append(persistence == null ? "DRY_RUN_ONLY" : "COMPLETE").append("  \n");
        out.append("Existing production weights changed: NO  \n");
        out.append("Existing HIGH/MEDIUM thresholds changed: NO  \n");
        out.append("Explicit persistence decision threshold configured: YES  \n");
        out.append("Calibration recommendation thresholds adopted: NO  \n");
        out.append("original_id used for production decision: NO  \n");
        out.append("original_id used for validation only: YES  \n");
        out.append("Customer data modified: NO  \n");
        out.append("Embedding data modified: NO  \n");
        out.append("Flyway changed: NO  \n");
        out.append("Merge/review/frontend implemented: NO  \n");
        out.append("duplicate_pairs persisted: ").append(persisted).append("  \n");
        out.append("duplicate_reviews persisted: 0\n");
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.4f", value);
    }

    private static String six(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
