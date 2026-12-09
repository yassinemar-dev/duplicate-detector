package com.smartdup.candidaterecall;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.repository.CandidateEmbeddingRepositoryImpl;
import com.smartdup.repository.CandidateMatch;
import com.smartdup.service.CandidateRetrievalService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only Phase 6.3 evaluation against the real stored production embeddings.
 *
 * <p>This service calls the same pgvector repository fragment used by the
 * candidate endpoint. It never calls Ollama, never generates or changes an
 * embedding, and never writes to any table. topK=100 is sent directly to the
 * repository because the public endpoint intentionally caps topK at 50.</p>
 */
@Service
@Transactional(readOnly = true)
public class CandidateRecallService {

    private static final int EXPECTED_POSITIVE_RELATIONSHIPS = 150;
    private static final int ENDPOINT_RANK_CONTEXT_TOP_K = 50;

    private static final String POSITIVES_SQL = """
            SELECT duplicate.id AS duplicate_customer_id,
                   original.id AS original_customer_id
            FROM customers duplicate
            LEFT JOIN customers original ON original.id = duplicate.original_id
            WHERE duplicate.original_id IS NOT NULL
            ORDER BY duplicate.id
            """;

    private static final String CONTEXT_SQL = """
            SELECT
                (SELECT count(*) FROM customers) AS total_customers,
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

    private final CandidateEmbeddingRepositoryImpl candidateEmbeddingRepository;
    private final CandidateRetrievalService candidateRetrievalService;
    private final JdbcTemplate jdbcTemplate;
    private final String model;
    private final int dimensions;

    public CandidateRecallService(CandidateEmbeddingRepositoryImpl candidateEmbeddingRepository,
                                  CandidateRetrievalService candidateRetrievalService,
                                  JdbcTemplate jdbcTemplate,
                                  @Value("${app.embedding.model}") String model,
                                  @Value("${app.embedding.dimensions}") int dimensions) {
        this.candidateEmbeddingRepository = candidateEmbeddingRepository;
        this.candidateRetrievalService = candidateRetrievalService;
        this.jdbcTemplate = jdbcTemplate;
        this.model = model;
        this.dimensions = dimensions;
    }

    public CandidateRecallResult evaluate() {
        List<PositiveRelationship> positives = loadPositives();
        CandidateRecallResult.Context context = loadContext();

        Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> candidateMatches =
                loadCandidateMatches(positives);
        Map<Long, List<CandidateCustomerResponse>> endpointResults =
                loadEndpointRankContext(positives);

        return CandidateRecallEvaluator.evaluate(
                context, positives, candidateMatches, endpointResults);
    }

    private List<PositiveRelationship> loadPositives() {
        List<PositiveRelationship> positives = jdbcTemplate.query(POSITIVES_SQL, (resultSet, rowNumber) -> {
            long duplicateId = resultSet.getLong("duplicate_customer_id");
            long originalId = resultSet.getLong("original_customer_id");
            if (resultSet.wasNull()) {
                throw new IllegalStateException(
                        "Duplicate customer " + duplicateId + " references a missing original customer");
            }
            return new PositiveRelationship(duplicateId, originalId);
        });

        if (positives.size() != EXPECTED_POSITIVE_RELATIONSHIPS) {
            throw new IllegalStateException(
                    "Expected " + EXPECTED_POSITIVE_RELATIONSHIPS
                            + " original_id relationships, found " + positives.size());
        }
        return positives;
    }

    private CandidateRecallResult.Context loadContext() {
        CandidateRecallResult.Context context = jdbcTemplate.queryForObject(
                CONTEXT_SQL,
                (resultSet, rowNumber) -> {
                    Object flywayVersion = resultSet.getObject("flyway_version");
                    int version;
                    if (flywayVersion instanceof Number number) {
                        version = number.intValue();
                    } else if (flywayVersion instanceof String text) {
                        version = Integer.parseInt(text);
                    } else {
                        throw new IllegalStateException("No successful Flyway migration version found");
                    }
                    long totalCustomers = resultSet.getLong("total_customers");
                    long activeEmbeddings = resultSet.getLong("active_embeddings");
                    return new CandidateRecallResult.Context(
                            model,
                            dimensions,
                            totalCustomers,
                            activeEmbeddings,
                            Math.max(0, totalCustomers - activeEmbeddings),
                            resultSet.getLong("total_embedding_rows"),
                            resultSet.getLong("duplicate_pairs"),
                            resultSet.getLong("duplicate_reviews"),
                            version);
                },
                model);
        if (context == null) {
            throw new IllegalStateException("Candidate recall context query returned no row");
        }
        return context;
    }

    private Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> loadCandidateMatches(
            List<PositiveRelationship> positives) {

        Map<CandidateRecallQueryKey, Map<Long, List<CandidateMatch>>> results = new LinkedHashMap<>();
        for (CandidateRecallQueryKey query : evaluationQueries()) {
            Map<Long, List<CandidateMatch>> bySource = new LinkedHashMap<>();
            for (PositiveRelationship positive : positives) {
                bySource.put(
                        positive.duplicateCustomerId(),
                        candidateEmbeddingRepository.findSimilarCustomers(
                                positive.duplicateCustomerId(),
                                model,
                                query.minSimilarity(),
                                query.topK()));
            }
            results.put(query, bySource);
        }
        return results;
    }

    private Map<Long, List<CandidateCustomerResponse>> loadEndpointRankContext(
            List<PositiveRelationship> positives) {

        Map<Long, List<CandidateCustomerResponse>> endpointResults = new LinkedHashMap<>();
        for (PositiveRelationship positive : positives) {
            endpointResults.put(
                    positive.duplicateCustomerId(),
                    candidateRetrievalService.findCandidates(
                                    positive.duplicateCustomerId(),
                                    ENDPOINT_RANK_CONTEXT_TOP_K,
                                    CandidateRecallEvaluator.BASE_MIN_SIMILARITY)
                            .results());
        }
        return endpointResults;
    }

    private static Set<CandidateRecallQueryKey> evaluationQueries() {
        Set<CandidateRecallQueryKey> queries = new LinkedHashSet<>();
        for (int topK : CandidateRecallEvaluator.TOP_K_VALUES) {
            queries.add(new CandidateRecallQueryKey(
                    CandidateRecallEvaluator.BASE_MIN_SIMILARITY, topK));
        }
        for (double minSimilarity : CandidateRecallEvaluator.MIN_SIMILARITY_VALUES) {
            queries.add(new CandidateRecallQueryKey(minSimilarity, 10));
            queries.add(new CandidateRecallQueryKey(minSimilarity, 50));
        }
        return queries;
    }
}
