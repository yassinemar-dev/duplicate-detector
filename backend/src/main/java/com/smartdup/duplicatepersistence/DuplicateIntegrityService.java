package com.smartdup.duplicatepersistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads duplicate-pair integrity facts directly from PostgreSQL so the checks
 * do not rely only on in-memory application state.
 */
@Service
@Transactional(readOnly = true)
public class DuplicateIntegrityService {

    private static final String INTEGRITY_SQL = """
            SELECT
                (SELECT count(*) FROM duplicate_pairs) AS total_pairs,
                (SELECT count(*)
                   FROM duplicate_pairs
                  WHERE customer_a_id IS NOT NULL
                    AND customer_b_id IS NOT NULL) AS total_customer_pairs,
                (SELECT count(*)
                   FROM (
                       SELECT DISTINCT
                              LEAST(customer_a_id, customer_b_id) AS first_id,
                              GREATEST(customer_a_id, customer_b_id) AS second_id
                         FROM duplicate_pairs
                        WHERE customer_a_id IS NOT NULL
                          AND customer_b_id IS NOT NULL
                   ) distinct_pairs) AS distinct_unordered_customer_pairs,
                (SELECT count(*)
                   FROM duplicate_pairs
                  WHERE customer_a_id = customer_b_id) AS self_pairs,
                (SELECT count(*)
                   FROM duplicate_pairs dp
                  WHERE dp.customer_a_id IS NOT NULL
                    AND (NOT EXISTS (SELECT 1 FROM customers c WHERE c.id = dp.customer_a_id)
                         OR NOT EXISTS (SELECT 1 FROM customers c WHERE c.id = dp.customer_b_id))) AS invalid_customer_ids,
                (SELECT count(*)
                   FROM duplicate_pairs
                  WHERE similarity IS NULL OR similarity < 0.0 OR similarity > 1.0) AS invalid_scores,
                (SELECT count(*)
                   FROM duplicate_pairs
                  WHERE status <> 'PENDING') AS non_pending_pairs,
                (SELECT count(*) FROM duplicate_reviews) AS duplicate_reviews
            """;

    private final JdbcTemplate jdbcTemplate;

    public DuplicateIntegrityService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public DatabaseIntegrity check() {
        DatabaseIntegrity raw = jdbcTemplate.queryForObject(INTEGRITY_SQL, (rs, rowNumber) ->
                new DatabaseIntegrity(
                        rs.getLong("total_pairs"),
                        rs.getLong("total_customer_pairs"),
                        rs.getLong("distinct_unordered_customer_pairs"),
                        rs.getLong("self_pairs"),
                        0,
                        rs.getLong("invalid_customer_ids"),
                        rs.getLong("invalid_scores"),
                        rs.getLong("non_pending_pairs"),
                        rs.getLong("duplicate_reviews")));

        if (raw == null) {
            throw new IllegalStateException("Duplicate integrity query returned no row");
        }

        long reversedDuplicates = raw.totalCustomerPairs() - raw.distinctUnorderedCustomerPairs();
        return new DatabaseIntegrity(
                raw.totalPairs(),
                raw.totalCustomerPairs(),
                raw.distinctUnorderedCustomerPairs(),
                raw.selfPairs(),
                reversedDuplicates,
                raw.invalidCustomerIds(),
                raw.invalidScores(),
                raw.nonPendingPairs(),
                raw.duplicateReviews());
    }
}
