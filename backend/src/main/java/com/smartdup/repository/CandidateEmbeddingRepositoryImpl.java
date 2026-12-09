package com.smartdup.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * PostgreSQL/pgvector implementation of candidate retrieval.
 *
 * <p>The source vector comes from the database in a common table expression, so
 * no vector is ever built from request text. Every value is bound as a JDBC
 * parameter; the only dynamic content is the fixed SQL statement.</p>
 *
 * <p>Cosine distance is computed with pgvector's {@code <=>} operator. Similarity
 * is {@code 1 - distance}, clamped to [0, 1]. The {@code DISTINCT ON} layer
 * defends against duplicate customer rows even though the schema already
 * enforces at most one active vector per customer/model.</p>
 */
@Repository
public class CandidateEmbeddingRepositoryImpl implements CandidateEmbeddingRepository {

    private static final String FIND_SIMILAR_CUSTOMERS = """
            WITH source AS (
                SELECT embedding
                FROM record_embeddings
                WHERE customer_id = ?
                  AND model = ?
                  AND is_active = TRUE
            ),
            scored AS (
                SELECT
                    candidate.customer_id AS customer_id,
                    candidate.model AS embedding_model,
                    candidate.embedding <=> source.embedding AS cosine_distance
                FROM record_embeddings candidate
                CROSS JOIN source
                WHERE candidate.customer_id IS NOT NULL
                  AND candidate.customer_id <> ?
                  AND candidate.is_active = TRUE
                  AND candidate.model = ?
            ),
            deduplicated AS (
                SELECT DISTINCT ON (customer_id)
                    customer_id,
                    embedding_model,
                    cosine_distance,
                    LEAST(1.0, GREATEST(0.0, 1.0 - cosine_distance)) AS similarity
                FROM scored
                WHERE LEAST(1.0, GREATEST(0.0, 1.0 - cosine_distance)) >= ?
                ORDER BY customer_id, cosine_distance
            )
            SELECT customer_id, similarity, cosine_distance, embedding_model
            FROM deduplicated
            ORDER BY cosine_distance
            LIMIT ?
            """;

    private final JdbcTemplate jdbcTemplate;

    public CandidateEmbeddingRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<CandidateMatch> findSimilarCustomers(long customerId,
                                                     String model,
                                                     double minSimilarity,
                                                     int topK) {
        return jdbcTemplate.query(
                FIND_SIMILAR_CUSTOMERS,
                (resultSet, rowNumber) -> new CandidateMatch(
                        resultSet.getLong("customer_id"),
                        resultSet.getDouble("similarity"),
                        resultSet.getDouble("cosine_distance"),
                        resultSet.getString("embedding_model")),
                customerId,
                model,
                customerId,
                model,
                minSimilarity,
                topK);
    }
}
