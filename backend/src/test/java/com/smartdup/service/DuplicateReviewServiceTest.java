package com.smartdup.service;

import com.smartdup.dto.DuplicatePairDetailResponse;
import com.smartdup.dto.DuplicateReviewRequest;
import com.smartdup.dto.DuplicateReviewResponse;
import com.smartdup.dto.DuplicateReviewSubmissionResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateReview;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.entity.ReviewDecision;
import com.smartdup.exception.BadRequestException;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.mapper.CustomerMapper;
import com.smartdup.mapper.DuplicatePairMapper;
import com.smartdup.mapper.ProductMapper;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.DuplicateReviewRepository;
import com.smartdup.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DuplicateReviewServiceTest {

    private static final OffsetDateTime CREATED =
            OffsetDateTime.parse("2026-11-03T14:00:00Z");

    @Mock
    private DuplicatePairRepository duplicatePairRepository;

    @Mock
    private DuplicateReviewRepository duplicateReviewRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private EntityManager entityManager;

    private DuplicateReviewService duplicateReviewService;

    @BeforeEach
    void setUp() {
        duplicateReviewService = new DuplicateReviewService(
                duplicatePairRepository,
                duplicateReviewRepository,
                customerRepository,
                productRepository,
                new DuplicatePairMapper(new CustomerMapper(), new ProductMapper()),
                entityManager);
    }

    @Test
    void getReturnsPairDetailWithBothCustomers() {
        DuplicatePair pair = pair(1L, 1L, 801L, DuplicateStatus.PENDING);
        when(duplicatePairRepository.findById(1L)).thenReturn(Optional.of(pair));
        when(customerRepository.findAllById(Set.of(1L, 801L)))
                .thenReturn(List.of(
                        customer(1L, "Alexandrie Renault", false, null),
                        customer(801L, "Alexandrie Renaubt", true, 1L)));

        DuplicatePairDetailResponse detail = duplicateReviewService.get(1L);

        assertThat(detail.id()).isEqualTo(1L);
        assertThat(detail.type()).isEqualTo("CUSTOMER");
        assertThat(detail.customerA().id()).isEqualTo(1L);
        assertThat(detail.customerA().fullName()).isEqualTo("Alexandrie Renault");
        assertThat(detail.customerB().id()).isEqualTo(801L);
        assertThat(detail.customerB().seedDuplicate()).isTrue();
        assertThat(detail.productA()).isNull();
        assertThat(detail.similarity()).isEqualTo(0.93);
        assertThat(detail.status()).isEqualTo(DuplicateStatus.PENDING);
    }

    @Test
    void getThrowsNotFoundForMissingPair() {
        when(duplicatePairRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> duplicateReviewService.get(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Duplicate pair 999 was not found");
    }

    @Test
    void submitAppendsReviewAndUpdatesStatusInOneTransaction() {
        DuplicatePair pair = pair(1L, 1L, 801L, DuplicateStatus.PENDING);
        when(duplicatePairRepository.findById(1L)).thenReturn(Optional.of(pair));
        when(duplicateReviewRepository.saveAndFlush(any(DuplicateReview.class)))
                .thenAnswer(invocation -> {
                    DuplicateReview saved = invocation.getArgument(0);
                    ReflectionTestUtils.setField(saved, "id", 7L);
                    ReflectionTestUtils.setField(saved, "createdAt", CREATED);
                    return saved;
                });
        when(customerRepository.findAllById(Set.of(1L, 801L)))
                .thenReturn(List.of(
                        customer(1L, "Alexandrie Renault", false, null),
                        customer(801L, "Alexandrie Renaubt", true, 1L)));

        DuplicateReviewSubmissionResponse result = duplicateReviewService.submit(
                1L, new DuplicateReviewRequest(
                        ReviewDecision.CONFIRMED, "alice@example.fr", "Same person"));

        assertThat(pair.getStatus()).isEqualTo(DuplicateStatus.CONFIRMED);
        assertThat(result.pair().status()).isEqualTo(DuplicateStatus.CONFIRMED);
        assertThat(result.review().id()).isEqualTo(7L);
        assertThat(result.review().duplicatePairId()).isEqualTo(1L);
        assertThat(result.review().reviewer()).isEqualTo("alice@example.fr");
        assertThat(result.review().decision()).isEqualTo(ReviewDecision.CONFIRMED);
        assertThat(result.review().comment()).isEqualTo("Same person");

        verify(duplicateReviewRepository).saveAndFlush(any(DuplicateReview.class));
        verify(duplicatePairRepository).saveAndFlush(pair);
        verify(entityManager, times(2)).refresh(any());
    }

    @Test
    void submitAllowsReReviewOfConfirmedPairWithoutRemovingHistory() {
        DuplicatePair pair = pair(1L, 1L, 801L, DuplicateStatus.CONFIRMED);
        when(duplicatePairRepository.findById(1L)).thenReturn(Optional.of(pair));
        when(duplicateReviewRepository.saveAndFlush(any(DuplicateReview.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DuplicateReviewSubmissionResponse result = duplicateReviewService.submit(
                1L, new DuplicateReviewRequest(
                        ReviewDecision.REJECTED, "bob@example.fr", "Different people"));

        assertThat(pair.getStatus()).isEqualTo(DuplicateStatus.REJECTED);
        assertThat(result.pair().status()).isEqualTo(DuplicateStatus.REJECTED);
        verify(duplicateReviewRepository).saveAndFlush(any(DuplicateReview.class));
        verify(duplicateReviewRepository, never()).deleteById(any());
    }

    @Test
    void submitAllowsSkipFromPendingPair() {
        DuplicatePair pair = pair(1L, 1L, 801L, DuplicateStatus.PENDING);
        when(duplicatePairRepository.findById(1L)).thenReturn(Optional.of(pair));
        when(duplicateReviewRepository.saveAndFlush(any(DuplicateReview.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DuplicateReviewSubmissionResponse result = duplicateReviewService.submit(
                1L, new DuplicateReviewRequest(
                        ReviewDecision.SKIPPED, "alice@example.fr", "Needs more data"));

        assertThat(result.pair().status()).isEqualTo(DuplicateStatus.SKIPPED);
        assertThat(result.review().decision()).isEqualTo(ReviewDecision.SKIPPED);
    }

    @Test
    void submitRejectsMissingDecision() {
        DuplicatePair pair = pair(1L, 1L, 801L, DuplicateStatus.PENDING);
        when(duplicatePairRepository.findById(1L)).thenReturn(Optional.of(pair));

        assertThatThrownBy(() -> duplicateReviewService.submit(
                1L, new DuplicateReviewRequest(null, "alice@example.fr", null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("decision is required");
        verifyNoInteractions(duplicateReviewRepository);
    }

    @Test
    void submitThrowsNotFoundForMissingPair() {
        when(duplicatePairRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> duplicateReviewService.submit(
                999L, new DuplicateReviewRequest(
                        ReviewDecision.CONFIRMED, "alice@example.fr", null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Duplicate pair 999 was not found");
        verifyNoInteractions(duplicateReviewRepository);
    }

    @Test
    void listReviewsReturnsHistoryNewestFirst() {
        DuplicatePair pair = pair(1L, 1L, 801L, DuplicateStatus.REJECTED);
        DuplicateReview newer = review(9L, 1L, "bob@example.fr",
                ReviewDecision.REJECTED, CREATED.plusDays(2));
        DuplicateReview older = review(8L, 1L, "alice@example.fr",
                ReviewDecision.SKIPPED, CREATED.plusDays(1));
        Pageable requested = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        when(duplicatePairRepository.findById(1L)).thenReturn(Optional.of(pair));
        when(duplicateReviewRepository.findByDuplicatePairId(eq(1L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(newer, older), requested, 2));

        PageResponse<DuplicateReviewResponse> page =
                duplicateReviewService.listReviews(1L, 0, 20, null);

        assertThat(page.content()).extracting(DuplicateReviewResponse::id)
                .containsExactly(9L, 8L);
        assertThat(page.content()).extracting(DuplicateReviewResponse::decision)
                .containsExactly(ReviewDecision.REJECTED, ReviewDecision.SKIPPED);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(duplicateReviewRepository).findByDuplicatePairId(eq(1L), pageable.capture());
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt")).isNotNull();
        assertThat(pageable.getValue().getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void listReviewsThrowsNotFoundForMissingPair() {
        when(duplicatePairRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> duplicateReviewService.listReviews(999L, 0, 20, null))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Duplicate pair 999 was not found");
        verifyNoInteractions(duplicateReviewRepository);
    }

    private static DuplicatePair pair(long id,
                                      long customerA,
                                      long customerB,
                                      DuplicateStatus status) {
        DuplicatePair pair = new DuplicatePair(
                customerA, customerB, null, null, 0.93, status);
        ReflectionTestUtils.setField(pair, "id", id);
        ReflectionTestUtils.setField(pair, "createdAt", CREATED);
        ReflectionTestUtils.setField(pair, "updatedAt", CREATED);
        return pair;
    }

    private static Customer customer(long id,
                                     String name,
                                     boolean seedDuplicate,
                                     Long originalId) {
        Customer customer = new Customer(name, name.toLowerCase().replace(' ', '.') + "@example.fr",
                "0600000000", "12 rue de la Paix", "Paris", seedDuplicate, originalId);
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private static DuplicateReview review(long id,
                                          long pairId,
                                          String reviewer,
                                          ReviewDecision decision,
                                          OffsetDateTime createdAt) {
        DuplicateReview review = new DuplicateReview(pairId, reviewer, decision, null);
        ReflectionTestUtils.setField(review, "id", id);
        ReflectionTestUtils.setField(review, "createdAt", createdAt);
        return review;
    }
}
