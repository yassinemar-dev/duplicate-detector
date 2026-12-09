package com.smartdup.duplicatepersistence;

import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.repository.DuplicatePairRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Controlled Phase 6.4 workflow: evaluate first, validate against the labelled
 * set, then persist only qualifying canonical pairs.
 *
 * <p>Persistence is idempotent. Existing canonical or reversed pairs are
 * skipped, and the V3 unique expression index is the final database-level
 * guard. This service never changes customers, embeddings or reviews.</p>
 */
@Service
public class DuplicatePersistenceService {

    private static final String CONTEXT_SQL = """
            SELECT
                (SELECT count(*) FROM customers) AS customers,
                (SELECT count(DISTINCT customer_id)
                   FROM record_embeddings
                  WHERE model = ? AND is_active = TRUE) AS active_embeddings,
                (SELECT count(*) FROM record_embeddings) AS total_embedding_rows,
                (SELECT count(*) FROM duplicate_pairs) AS duplicate_pairs,
                (SELECT count(*) FROM duplicate_reviews) AS duplicate_reviews,
                (SELECT max(version)
                   FROM flyway_schema_history
                  WHERE success = TRUE) AS flyway_version
            """;

    private final DuplicateDecisionService decisionService;
    private final DuplicateValidationService validationService;
    private final DuplicateIntegrityService integrityService;
    private final DuplicatePairRepository duplicatePairRepository;
    private final JdbcTemplate jdbcTemplate;
    private final String model;

    public DuplicatePersistenceService(DuplicateDecisionService decisionService,
                                       DuplicateValidationService validationService,
                                       DuplicateIntegrityService integrityService,
                                       DuplicatePairRepository duplicatePairRepository,
                                       JdbcTemplate jdbcTemplate,
                                       @Value("${app.embedding.model}") String model) {
        this.decisionService = decisionService;
        this.validationService = validationService;
        this.integrityService = integrityService;
        this.duplicatePairRepository = duplicatePairRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.model = model;
    }

    @Transactional(readOnly = true)
    public DuplicatePersistenceResult dryRun() {
        DuplicateDecisionResult decision = decisionService.evaluateAll();
        ValidationResult validation = validationService.validate(decision.qualifyingPairs());

        return new DuplicatePersistenceResult(
                DuplicatePersistenceResult.Mode.DRY_RUN,
                decision.config(),
                loadContext(),
                decision.evaluatedCustomers(),
                decision.qualifyingPairs(),
                validation,
                integrityService.check(),
                0,
                0);
    }

    @Transactional
    public DuplicatePersistenceResult persist() {
        DuplicateDecisionResult decision = decisionService.evaluateAll();
        ValidationResult validation = validationService.validate(decision.qualifyingPairs());
        if (!validation.acceptable()) {
            throw new IllegalStateException(
                    "Refusing to persist duplicate pairs because dry-run validation failed: "
                            + String.join("; ", validation.issues()));
        }

        List<DuplicatePair> toPersist = new ArrayList<>();
        int skipped = 0;
        for (QualifyingDuplicatePair pair : decision.qualifyingPairs()) {
            if (duplicatePairRepository.existsByCanonicalCustomerPair(
                    pair.pairKey().firstCustomerId(), pair.pairKey().secondCustomerId())) {
                skipped++;
                continue;
            }
            toPersist.add(new DuplicatePair(
                    pair.pairKey().firstCustomerId(),
                    pair.pairKey().secondCustomerId(),
                    null,
                    null,
                    pair.hybridScore(),
                    DuplicateStatus.PENDING));
        }

        List<DuplicatePair> persisted = duplicatePairRepository.saveAllAndFlush(toPersist);

        return new DuplicatePersistenceResult(
                DuplicatePersistenceResult.Mode.PERSIST,
                decision.config(),
                loadContext(),
                decision.evaluatedCustomers(),
                decision.qualifyingPairs(),
                validation,
                integrityService.check(),
                skipped,
                persisted.size());
    }

    private DuplicatePersistenceResult.DatabaseContext loadContext() {
        DuplicatePersistenceResult.DatabaseContext context = jdbcTemplate.queryForObject(
                CONTEXT_SQL,
                (rs, rowNumber) -> new DuplicatePersistenceResult.DatabaseContext(
                        rs.getLong("customers"),
                        rs.getLong("active_embeddings"),
                        0,
                        rs.getLong("total_embedding_rows"),
                        rs.getLong("duplicate_pairs"),
                        rs.getLong("duplicate_reviews"),
                        rs.getInt("flyway_version")),
                model);
        if (context == null) {
            throw new IllegalStateException("Duplicate persistence context query returned no row");
        }

        long missing = Math.max(0, context.customers() - context.activeEmbeddings());
        return new DuplicatePersistenceResult.DatabaseContext(
                context.customers(),
                context.activeEmbeddings(),
                missing,
                context.totalEmbeddingRows(),
                context.duplicatePairs(),
                context.duplicateReviews(),
                context.flywayVersion());
    }
}
