package com.smartdup.service;

import com.smartdup.dto.CustomerEmbeddingResponse;
import com.smartdup.dto.EmbeddingBatchResponse;
import com.smartdup.dto.EmbeddingGenerationStatus;
import com.smartdup.entity.Customer;
import com.smartdup.exception.EmbeddingUnavailableException;
import com.smartdup.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmbeddingBatchServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private EmbeddingGenerationService generationService;

    private EmbeddingBatchService batchService;

    @BeforeEach
    void setUp() {
        batchService = new EmbeddingBatchService(customerRepository, generationService, 2);
    }

    @Test
    void processesBatchesAndTracksEveryOutcome() {
        Customer first = customer(1L);
        Customer second = customer(2L);
        Customer third = customer(3L);
        Customer fourth = customer(4L);
        Page<Customer> page1 = new PageImpl<>(List.of(first, second), PageRequest.of(0, 2), 4);
        Page<Customer> page2 = new PageImpl<>(List.of(third, fourth), PageRequest.of(1, 2), 4);

        when(customerRepository.count()).thenReturn(4L);
        when(customerRepository.findAll(any(Pageable.class))).thenReturn(page1, page2);
        when(generationService.generateForCustomer(1L))
                .thenReturn(response(1L, EmbeddingGenerationStatus.GENERATED));
        when(generationService.generateForCustomer(2L))
                .thenReturn(response(2L, EmbeddingGenerationStatus.SKIPPED));
        when(generationService.generateForCustomer(3L))
                .thenReturn(response(3L, EmbeddingGenerationStatus.REUSED));
        when(generationService.generateForCustomer(4L))
                .thenThrow(new EmbeddingUnavailableException("Ollama down"));

        EmbeddingBatchResponse result = batchService.generateAll(null, null);

        assertThat(result.batchSize()).isEqualTo(2);
        assertThat(result.totalCustomers()).isEqualTo(4);
        assertThat(result.selectedCustomers()).isEqualTo(4);
        assertThat(result.processedCustomers()).isEqualTo(4);
        assertThat(result.generated()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.reused()).isEqualTo(1);
        assertThat(result.failed()).isEqualTo(1);
        assertThat(result.failures()).hasSize(1);
        assertThat(result.failures().get(0).customerId()).isEqualTo(4L);
        assertThat(result.failures().get(0).message()).contains("Ollama down");
    }

    @Test
    void honoursMaxCustomersWithoutProcessingTheRest() {
        Customer first = customer(1L);
        Customer second = customer(2L);
        when(customerRepository.count()).thenReturn(4L);
        when(customerRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(0, 2), 4));
        when(generationService.generateForCustomer(1L))
                .thenReturn(response(1L, EmbeddingGenerationStatus.GENERATED));

        EmbeddingBatchResponse result = batchService.generateAll(2, 1);

        assertThat(result.selectedCustomers()).isEqualTo(1);
        assertThat(result.processedCustomers()).isEqualTo(1);
        assertThat(result.generated()).isEqualTo(1);
        verify(generationService, never()).generateForCustomer(2L);
    }

    @Test
    void usesConfiguredDefaultBatchSize() {
        when(customerRepository.count()).thenReturn(0L);

        EmbeddingBatchResponse result = batchService.generateAll(null, null);

        assertThat(result.batchSize()).isEqualTo(2);
        assertThat(result.processedCustomers()).isZero();
        verify(generationService, never()).generateForCustomer(anyLong());
    }

    private static Customer customer(long id) {
        Customer customer = new Customer("Customer " + id, "customer" + id + "@example.fr",
                "060000000" + id, "1 rue " + id, "Paris", false, null);
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private static CustomerEmbeddingResponse response(long customerId,
                                                      EmbeddingGenerationStatus status) {
        return new CustomerEmbeddingResponse(
                1L,
                customerId,
                "nomic-embed-text",
                768,
                "a".repeat(64),
                1L,
                true,
                status,
                OffsetDateTime.parse("2026-11-04T16:00:00Z"));
    }
}
