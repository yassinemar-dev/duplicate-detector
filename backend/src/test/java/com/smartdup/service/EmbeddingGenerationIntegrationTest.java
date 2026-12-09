package com.smartdup.service;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingGenerationStatus;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Exercises the real repositories and PostgreSQL schema while mocking only the
 * Ollama model. The surrounding test transaction is rolled back, so no rows are
 * left in the development database.
 */
@SpringBootTest
@Transactional
class EmbeddingGenerationIntegrationTest {

    private static final String MODEL = "nomic-embed-text";

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private RecordEmbeddingRepository embeddingRepository;

    @Autowired
    private EmbeddingGenerationService generationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @MockitoBean
    private EmbeddingModel embeddingModel;

    @Test
    void persistsSkipsAndRegeneratesAcrossContentVersions() {
        String originalEmail = "integration.customer@example.fr";
        Customer customer = customerRepository.saveAndFlush(new Customer(
                "Integration Customer", originalEmail, "0600000000",
                "1 rue de Test", "Paris", false, null));

        when(embeddingModel.call(any(EmbeddingRequest.class)))
                .thenReturn(response(vector(0.1f)));

        CustomerEmbeddingResponse first = generationService.generateForCustomer(customer.getId());

        assertThat(first.status()).isEqualTo(EmbeddingGenerationStatus.GENERATED);
        assertThat(first.customerId()).isEqualTo(customer.getId());
        assertThat(first.model()).isEqualTo(MODEL);
        assertThat(first.dimensions()).isEqualTo(768);
        assertThat(first.entityVersion()).isEqualTo(1L);
        assertThat(first.contentHash()).matches("^[0-9a-f]{64}$");
        assertThat(first.createdAt()).isNotNull();
        assertThat(embeddingRepository.countByCustomerId(customer.getId())).isEqualTo(1);

        RecordEmbedding active = embeddingRepository
                .findByCustomerIdAndModelAndActiveTrue(customer.getId(), MODEL)
                .orElseThrow();
        assertThat(active.getEmbedding()).hasSize(768);
        assertThat(active.isActive()).isTrue();

        CustomerEmbeddingResponse second = generationService.generateForCustomer(customer.getId());

        assertThat(second.status()).isEqualTo(EmbeddingGenerationStatus.SKIPPED);
        assertThat(embeddingRepository.countByCustomerId(customer.getId())).isEqualTo(1);
        verify(embeddingModel, times(1)).call(any(EmbeddingRequest.class));

        jdbcTemplate.update("update customers set email = ? where id = ?",
                "integration.changed@example.fr", customer.getId());
        entityManager.clear();
        when(embeddingModel.call(any(EmbeddingRequest.class)))
                .thenReturn(response(vector(0.2f)));

        CustomerEmbeddingResponse third = generationService.generateForCustomer(customer.getId());

        assertThat(third.status()).isEqualTo(EmbeddingGenerationStatus.GENERATED);
        assertThat(third.entityVersion()).isEqualTo(2L);
        assertThat(third.contentHash()).isNotEqualTo(first.contentHash());
        assertThat(embeddingRepository.countByCustomerId(customer.getId())).isEqualTo(2);

        RecordEmbedding current = embeddingRepository
                .findByCustomerIdAndModelAndActiveTrue(customer.getId(), MODEL)
                .orElseThrow();
        assertThat(current.getContentHash()).isEqualTo(third.contentHash());
        RecordEmbedding superseded = embeddingRepository
                .findByCustomerIdAndModelAndContentHash(customer.getId(), MODEL, first.contentHash())
                .orElseThrow();
        assertThat(superseded.isActive()).isFalse();
        verify(embeddingModel, times(2)).call(any(EmbeddingRequest.class));

        jdbcTemplate.update("update customers set email = ? where id = ?",
                originalEmail, customer.getId());
        entityManager.clear();

        CustomerEmbeddingResponse fourth = generationService.generateForCustomer(customer.getId());

        assertThat(fourth.status()).isEqualTo(EmbeddingGenerationStatus.REUSED);
        assertThat(fourth.entityVersion()).isEqualTo(3L);
        assertThat(fourth.contentHash()).isEqualTo(first.contentHash());
        assertThat(embeddingRepository.countByCustomerId(customer.getId())).isEqualTo(2);

        RecordEmbedding reactivated = embeddingRepository
                .findByCustomerIdAndModelAndActiveTrue(customer.getId(), MODEL)
                .orElseThrow();
        assertThat(reactivated.getContentHash()).isEqualTo(first.contentHash());
        assertThat(reactivated.getEntityVersion()).isEqualTo(3L);
        verify(embeddingModel, times(2)).call(any(EmbeddingRequest.class));
    }

    private static EmbeddingResponse response(float[] vector) {
        return new EmbeddingResponse(List.of(new Embedding(vector, 0)));
    }

    private static float[] vector(float value) {
        float[] vector = new float[768];
        Arrays.fill(vector, value);
        return vector;
    }
}
