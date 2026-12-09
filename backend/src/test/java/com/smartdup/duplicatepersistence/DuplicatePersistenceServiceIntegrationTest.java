package com.smartdup.duplicatepersistence;

import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Exercises the full candidate -> decision -> persistence workflow against real
 * PostgreSQL/pgvector using a test-only embedding model. Validation is mocked
 * because the synthetic pair is not part of the 150 labelled production links.
 * Every write is rolled back.
 */
@SpringBootTest(properties = {
        "app.embedding.model=test-duplicate-persistence-model",
        "app.duplicate.persistence.decision-threshold=0.70",
        "app.duplicate.persistence.top-k=10",
        "app.duplicate.persistence.min-similarity=0.50"
})
@Transactional
class DuplicatePersistenceServiceIntegrationTest {

    private static final String MODEL = "test-duplicate-persistence-model";

    @Autowired
    private DuplicatePersistenceService persistenceService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RecordEmbeddingRepository embeddingRepository;

    @Autowired
    private DuplicatePairRepository duplicatePairRepository;

    @MockitoBean
    private DuplicateValidationService validationService;

    @BeforeEach
    void stubValidation() {
        when(validationService.validate(any())).thenReturn(new ValidationResult(
                150, 150, 1, 1, 0, 149, 0, 0, 0, true, List.of()));
    }

    @Test
    void persistsOneCanonicalPairAndIsIdempotentOnRerun() {
        Customer source = customer("Persistence Source");
        Customer duplicate = customer("Persistence Source");
        Customer unrelated = customer("Unrelated Customer");

        embed(source.getId(), basis(0));
        embed(duplicate.getId(), basis(0));
        embed(unrelated.getId(), basis(1));

        DuplicatePersistenceResult dryRun = persistenceService.dryRun();
        assertThat(dryRun.qualifyingPairs()).hasSize(1);
        assertThat(dryRun.qualifyingPairs().get(0).pairKey().firstCustomerId())
                .isEqualTo(Math.min(source.getId(), duplicate.getId()));
        assertThat(dryRun.qualifyingPairs().get(0).pairKey().secondCustomerId())
                .isEqualTo(Math.max(source.getId(), duplicate.getId()));

        long pairsBefore = duplicatePairRepository.count();

        DuplicatePersistenceResult first = persistenceService.persist();
        assertThat(first.persistedPairs()).isEqualTo(1);
        assertThat(first.skippedExistingPairs()).isZero();
        assertThat(duplicatePairRepository.count()).isEqualTo(pairsBefore + 1);
        assertThat(duplicatePairRepository.existsByCanonicalCustomerPair(
                source.getId(), duplicate.getId())).isTrue();
        assertThat(duplicatePairRepository.existsByCanonicalCustomerPair(
                duplicate.getId(), source.getId())).isTrue();

        DuplicatePersistenceResult second = persistenceService.persist();
        assertThat(second.persistedPairs()).isZero();
        assertThat(second.skippedExistingPairs()).isEqualTo(1);
        assertThat(duplicatePairRepository.count()).isEqualTo(pairsBefore + 1);
        assertThat(second.integrity().selfPairs()).isZero();
        assertThat(second.integrity().reversedDuplicates()).isZero();
        assertThat(second.integrity().invalidCustomerIds()).isZero();
        assertThat(second.integrity().invalidScores()).isZero();
    }

    private Customer customer(String fullName) {
        String unique = UUID.randomUUID().toString().substring(0, 8);
        return customerRepository.saveAndFlush(new Customer(
                fullName,
                unique + "@example.test",
                "0600000000",
                "1 rue de Test",
                "Casablanca",
                false,
                null));
    }

    private void embed(Long customerId, float[] vector) {
        String hash = UUID.randomUUID().toString().replace("-", "").repeat(2);
        embeddingRepository.saveAndFlush(new RecordEmbedding(
                customerId,
                null,
                MODEL,
                (short) 768,
                hash,
                1L,
                true,
                vector));
    }

    private static float[] basis(int axis) {
        float[] vector = new float[768];
        vector[axis] = 1.0f;
        return vector;
    }
}
