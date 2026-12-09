package com.smartdup.service;

import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.entity.Customer;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.repository.CandidateMatch;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for candidate retrieval orchestration. The repositories and the
 * scoring component are mocked, so these tests cover validation, field
 * loading, DTO mapping and hybrid ordering.
 */
@ExtendWith(MockitoExtension.class)
class CandidateRetrievalServiceTest {

    private static final String MODEL = "nomic-embed-text";
    private static final long CUSTOMER_ID = 1L;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private RecordEmbeddingRepository embeddingRepository;

    @Mock
    private HybridDuplicateScoringService scoringService;

    private CandidateRetrievalService service;

    @BeforeEach
    void setUp() {
        service = new CandidateRetrievalService(
                customerRepository, embeddingRepository, scoringService, MODEL);
    }

    @Test
    void returnsEmptyListWhenNoCandidateMatches() {
        Customer source = mock(Customer.class);
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(source));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(CUSTOMER_ID, MODEL))
                .thenReturn(Optional.of(mock(RecordEmbedding.class)));
        when(embeddingRepository.findSimilarCustomers(CUSTOMER_ID, MODEL, 0.5, 10))
                .thenReturn(List.of());

        CandidateSearchResponse response = service.findCandidates(CUSTOMER_ID, 10, 0.5);

        assertThat(response.sourceCustomerId()).isEqualTo(CUSTOMER_ID);
        assertThat(response.model()).isEqualTo(MODEL);
        assertThat(response.results()).isEmpty();
        assertThat(response.totalCandidates()).isZero();
        verify(customerRepository, never()).findAllById(any());
    }

    @Test
    void mapsScoresAndSortsByHybridScoreDescending() {
        Customer source = mock(Customer.class);
        Customer candidate802 = mock(Customer.class);
        Customer candidate101 = mock(Customer.class);
        when(candidate802.getId()).thenReturn(802L);
        when(candidate101.getId()).thenReturn(101L);

        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(source));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(CUSTOMER_ID, MODEL))
                .thenReturn(Optional.of(mock(RecordEmbedding.class)));
        when(embeddingRepository.findSimilarCustomers(CUSTOMER_ID, MODEL, 0.25, 5))
                .thenReturn(List.of(
                        new CandidateMatch(802L, 0.93, 0.07, MODEL),
                        new CandidateMatch(101L, 0.95, 0.05, MODEL)));
        when(customerRepository.findAllById(any())).thenReturn(List.of(candidate802, candidate101));
        when(scoringService.score(source, candidate802, 0.93))
                .thenReturn(new HybridScore(0.93, 0.96, 1.0, 1.0, 0.82, 0.934,
                        DuplicateConfidence.HIGH));
        when(scoringService.score(source, candidate101, 0.95))
                .thenReturn(new HybridScore(0.95, 0.10, 0.0, 0.0, 0.10, 0.60,
                        DuplicateConfidence.LOW));

        CandidateSearchResponse response = service.findCandidates(CUSTOMER_ID, 5, 0.25);

        assertThat(response.totalCandidates()).isEqualTo(2);
        assertThat(response.results()).containsExactly(
                new CandidateCustomerResponse(802L, MODEL, 0.07, 0.93, 0.96, 1.0, 1.0,
                        0.82, 0.934, DuplicateConfidence.HIGH),
                new CandidateCustomerResponse(101L, MODEL, 0.05, 0.95, 0.10, 0.0, 0.0,
                        0.10, 0.60, DuplicateConfidence.LOW));
    }

    @Test
    void rejectsMissingCustomer() {
        when(customerRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findCandidates(999L, 10, 0.5))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");

        verify(embeddingRepository, never())
                .findByCustomerIdAndModelAndActiveTrue(anyLong(), anyString());
        verify(embeddingRepository, never())
                .findSimilarCustomers(anyLong(), anyString(), anyDouble(), anyInt());
    }

    @Test
    void rejectsCustomerWithoutActiveEmbedding() {
        when(customerRepository.findById(CUSTOMER_ID)).thenReturn(Optional.of(mock(Customer.class)));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(CUSTOMER_ID, MODEL))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findCandidates(CUSTOMER_ID, 10, 0.5))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Active embedding")
                .hasMessageContaining(MODEL);

        verify(embeddingRepository, never())
                .findSimilarCustomers(anyLong(), anyString(), anyDouble(), anyInt());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, 51, 100})
    void rejectsTopKOutsideSupportedRange(int topK) {
        assertThatThrownBy(() -> service.findCandidates(CUSTOMER_ID, topK, 0.5))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("topK");

        verify(customerRepository, never()).findById(anyLong());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, -5.0, 2.0})
    void rejectsMinSimilarityOutsideZeroToOne(double minSimilarity) {
        assertThatThrownBy(() -> service.findCandidates(CUSTOMER_ID, 10, minSimilarity))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("minSimilarity");

        verify(customerRepository, never()).findById(anyLong());
    }

    @Test
    void rejectsNonFiniteMinSimilarity() {
        assertThatThrownBy(() -> service.findCandidates(CUSTOMER_ID, 10, Double.NaN))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("minSimilarity");
    }
}
