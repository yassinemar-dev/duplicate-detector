package com.smartdup.service;

import com.smartdup.config.DuplicatePersistenceProperties;
import com.smartdup.dto.CandidateCustomerResponse;
import com.smartdup.dto.CandidateSearchResponse;
import com.smartdup.dto.DuplicateConfidence;
import com.smartdup.dto.DuplicateDetectionResponse;
import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.RecordEmbedding;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.RecordEmbeddingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DuplicateDetectionServiceTest {

    @Mock
    private CandidateRetrievalService candidateRetrievalService;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private RecordEmbeddingRepository embeddingRepository;

    @Mock
    private DuplicatePairRepository duplicatePairRepository;

    private DuplicateDetectionService service;

    @BeforeEach
    void setUp() {
        DuplicatePersistenceProperties properties =
                new DuplicatePersistenceProperties(0.76, 50, 0.50);
        service = new DuplicateDetectionService(
                candidateRetrievalService,
                customerRepository,
                embeddingRepository,
                duplicatePairRepository,
                properties,
                "nomic-embed-text");
    }

    @Test
    void dryRunReturnsCountsAndDoesNotWrite() {
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer(1L)));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, "nomic-embed-text"))
                .thenReturn(Optional.of(org.mockito.Mockito.mock(RecordEmbedding.class)));
        when(candidateRetrievalService.findCandidates(1L, 50, 0.50))
                .thenReturn(new CandidateSearchResponse(1L, "nomic-embed-text", List.of(
                        candidate(801L, 0.93),
                        candidate(802L, 0.50)
                ), 2));
        when(duplicatePairRepository.existsByCanonicalCustomerPair(1L, 801L)).thenReturn(false);

        DuplicateDetectionResponse response = service.dryRun(1L, 0, 100);

        assertThat(response.mode()).isEqualTo("DRY_RUN");
        assertThat(response.sourcesScanned()).isEqualTo(1);
        assertThat(response.candidatesEvaluated()).isEqualTo(2);
        assertThat(response.qualifying()).isEqualTo(1);
        assertThat(response.inserted()).isZero();
        assertThat(response.alreadyExisting()).isZero();
        assertThat(response.skippedNoEmbedding()).isZero();
        assertThat(response.thresholdUsed()).isEqualTo(0.76);
        assertThat(response.sample()).hasSize(1);
        assertThat(response.sample().get(0).customerAId()).isEqualTo(1L);
        assertThat(response.sample().get(0).customerBId()).isEqualTo(801L);

        verify(duplicatePairRepository, never()).saveAndFlush(any());
    }

    @Test
    void missingEmbeddingIsCountedAndSkipped() {
        when(customerRepository.findById(99L)).thenReturn(Optional.of(customer(99L)));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(99L, "nomic-embed-text"))
                .thenReturn(Optional.empty());

        DuplicateDetectionResponse response = service.dryRun(99L, 0, 100);

        assertThat(response.sourcesScanned()).isEqualTo(1);
        assertThat(response.skippedNoEmbedding()).isEqualTo(1);
        assertThat(response.candidatesEvaluated()).isZero();
        assertThat(response.qualifying()).isZero();
        verify(candidateRetrievalService, never()).findCandidates(any(Long.class), any(Integer.class), any(Double.class));
        verify(duplicatePairRepository, never()).saveAndFlush(any());
    }

    @Test
    void persistInsertsCanonicalPairsAsPending() {
        when(customerRepository.findById(801L)).thenReturn(Optional.of(customer(801L)));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(801L, "nomic-embed-text"))
                .thenReturn(Optional.of(org.mockito.Mockito.mock(RecordEmbedding.class)));
        // candidate is lower id than source -> canonical should be (1,801)
        when(candidateRetrievalService.findCandidates(801L, 50, 0.50))
                .thenReturn(new CandidateSearchResponse(801L, "nomic-embed-text", List.of(
                        candidate(1L, 0.90)
                ), 1));
        when(duplicatePairRepository.existsByCanonicalCustomerPair(1L, 801L)).thenReturn(false);
        when(duplicatePairRepository.saveAndFlush(any(DuplicatePair.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DuplicateDetectionResponse response = service.persist(801L, 0, 100);

        assertThat(response.mode()).isEqualTo("PERSIST");
        assertThat(response.qualifying()).isEqualTo(1);
        assertThat(response.inserted()).isEqualTo(1);
        assertThat(response.alreadyExisting()).isZero();

        ArgumentCaptor<DuplicatePair> captor = ArgumentCaptor.forClass(DuplicatePair.class);
        verify(duplicatePairRepository).saveAndFlush(captor.capture());
        DuplicatePair saved = captor.getValue();
        assertThat(saved.getCustomerAId()).isEqualTo(1L);
        assertThat(saved.getCustomerBId()).isEqualTo(801L);
        assertThat(saved.getSimilarity()).isEqualTo(0.90);
        assertThat(saved.getStatus().name()).isEqualTo("PENDING");
    }

    @Test
    void persistIsIdempotentAndDoesNotOverwriteExistingPair() {
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer(1L)));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, "nomic-embed-text"))
                .thenReturn(Optional.of(org.mockito.Mockito.mock(RecordEmbedding.class)));
        when(candidateRetrievalService.findCandidates(1L, 50, 0.50))
                .thenReturn(new CandidateSearchResponse(1L, "nomic-embed-text", List.of(
                        candidate(801L, 0.93)
                ), 1));
        when(duplicatePairRepository.existsByCanonicalCustomerPair(1L, 801L)).thenReturn(true);

        DuplicateDetectionResponse response = service.persist(1L, 0, 100);

        assertThat(response.qualifying()).isEqualTo(1);
        assertThat(response.inserted()).isZero();
        assertThat(response.alreadyExisting()).isEqualTo(1);
        verify(duplicatePairRepository, never()).saveAndFlush(any());
    }

    @Test
    void pagedAllCustomersScanSkipsMissingEmbeddings() {
        when(customerRepository.findAll(PageRequest.of(0, 100, Sort.by("id"))))
                .thenReturn(new PageImpl<>(List.of(customer(1L), customer(2L))));
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(1L, "nomic-embed-text"))
                .thenReturn(Optional.empty());
        when(embeddingRepository.findByCustomerIdAndModelAndActiveTrue(2L, "nomic-embed-text"))
                .thenReturn(Optional.of(org.mockito.Mockito.mock(RecordEmbedding.class)));
        when(candidateRetrievalService.findCandidates(2L, 50, 0.50))
                .thenReturn(new CandidateSearchResponse(2L, "nomic-embed-text", List.of(), 0));

        DuplicateDetectionResponse response = service.dryRun(null, 0, 100);

        assertThat(response.sourcesScanned()).isEqualTo(2);
        assertThat(response.skippedNoEmbedding()).isEqualTo(1);
        assertThat(response.candidatesEvaluated()).isZero();
        verify(candidateRetrievalService, times(1)).findCandidates(eq(2L), eq(50), eq(0.50));
    }

    private static Customer customer(long id) {
        Customer c = new Customer("Name " + id, "u" + id + "@example.fr", "0600000000",
                "1 rue Test", "Paris", false, null);
        ReflectionTestUtils.setField(c, "id", id);
        return c;
    }

    private static CandidateCustomerResponse candidate(long customerId, double hybridScore) {
        // embedding/name/email/phone/address similarities are not decision inputs for this test;
        // hybridScore is precomputed as CandidateRetrievalService would return.
        return new CandidateCustomerResponse(
                customerId, "nomic-embed-text", 1.0 - hybridScore, hybridScore,
                0.9, 0.0, 1.0, 0.8, hybridScore,
                hybridScore >= 0.85 ? DuplicateConfidence.HIGH : DuplicateConfidence.MEDIUM);
    }
}
