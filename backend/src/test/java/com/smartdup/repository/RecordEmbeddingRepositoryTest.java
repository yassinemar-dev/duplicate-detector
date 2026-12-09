package com.smartdup.repository;

import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the content-hash and active-version invariants against the real
 * PostgreSQL schema. The surrounding test transaction is rolled back.
 */
@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.properties.hibernate.hbm2ddl.auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class RecordEmbeddingRepositoryTest {

    private static final String MODEL = "nomic-embed-text";

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RecordEmbeddingRepository embeddingRepository;

    @Test
    void findsActiveVersionAndTracksEntityVersions() {
        Customer customer = customer();
        RecordEmbedding first = embeddingRepository.saveAndFlush(embedding(customer.getId(), "a", 1L, true));

        assertThat(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(customer.getId(), MODEL))
                .contains(first);
        assertThat(embeddingRepository.findMaxEntityVersion(customer.getId(), MODEL)).isEqualTo(1L);

        first.deactivate();
        embeddingRepository.flush();
        RecordEmbedding second = embeddingRepository.saveAndFlush(embedding(customer.getId(), "b", 2L, true));

        assertThat(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(customer.getId(), MODEL))
                .contains(second);
        assertThat(embeddingRepository.findMaxEntityVersion(customer.getId(), MODEL)).isEqualTo(2L);
        assertThat(embeddingRepository.countByCustomerId(customer.getId())).isEqualTo(2);
    }

    @Test
    void rejectsTwoActiveEmbeddingsForTheSameCustomerAndModel() {
        Customer customer = customer();
        embeddingRepository.saveAndFlush(embedding(customer.getId(), "a", 1L, true));

        assertThatThrownBy(() -> embeddingRepository.saveAndFlush(
                embedding(customer.getId(), "b", 2L, true)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsDuplicateContentHashForTheSameCustomerAndModel() {
        Customer customer = customer();
        embeddingRepository.saveAndFlush(embedding(customer.getId(), "a", 1L, true));

        assertThatThrownBy(() -> embeddingRepository.saveAndFlush(
                embedding(customer.getId(), "a", 2L, false)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Customer customer() {
        return customerRepository.saveAndFlush(new Customer(
                "Embedding Repository Customer", "embedding.repository@example.fr",
                "0600000000", "1 rue de Test", "Paris", false, null));
    }

    private RecordEmbedding embedding(Long customerId, String hashCharacter, long version, boolean active) {
        float[] vector = new float[768];
        Arrays.fill(vector, 0.1f);
        return new RecordEmbedding(
                customerId,
                null,
                MODEL,
                (short) 768,
                hashCharacter.repeat(64),
                version,
                active,
                vector);
    }
}
