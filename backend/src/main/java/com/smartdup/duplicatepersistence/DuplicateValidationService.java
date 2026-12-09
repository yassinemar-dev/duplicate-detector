package com.smartdup.duplicatepersistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Loads the 150 known {@code original_id} relationships for validation only.
 * This service is never called by the production persistence path.
 */
@Service
@Transactional(readOnly = true)
public class DuplicateValidationService {

    private static final int EXPECTED_POSITIVE_RELATIONSHIPS = 150;

    private static final String POSITIVES_SQL = """
            SELECT duplicate.id AS duplicate_customer_id,
                   original.id AS original_customer_id
            FROM customers duplicate
            JOIN customers original ON original.id = duplicate.original_id
            WHERE duplicate.original_id IS NOT NULL
            """;

    private static final String CUSTOMER_IDS_SQL = "SELECT id FROM customers";

    private final JdbcTemplate jdbcTemplate;

    public DuplicateValidationService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public ValidationResult validate(Collection<QualifyingDuplicatePair> predictedPairs) {
        List<DuplicatePairKey> labelledPairs = loadLabelledPairs();
        Set<Long> knownCustomerIds = jdbcTemplate.queryForList(CUSTOMER_IDS_SQL, Long.class)
                .stream()
                .collect(Collectors.toSet());

        return DuplicateValidationEvaluator.evaluate(
                predictedPairs,
                labelledPairs,
                knownCustomerIds,
                EXPECTED_POSITIVE_RELATIONSHIPS);
    }

    private List<DuplicatePairKey> loadLabelledPairs() {
        return jdbcTemplate.query(POSITIVES_SQL, (resultSet, rowNumber) -> DuplicatePairKey.of(
                resultSet.getLong("duplicate_customer_id"),
                resultSet.getLong("original_customer_id")));
    }
}
