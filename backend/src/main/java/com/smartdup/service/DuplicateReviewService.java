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
import com.smartdup.entity.Product;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.mapper.DuplicatePairMapper;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.DuplicateReviewRepository;
import com.smartdup.repository.ProductRepository;
import com.smartdup.util.PaginationUtils;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class DuplicateReviewService {

    private static final Set<String> REVIEW_SORTABLE = Set.of("id", "createdAt", "decision");

    private final DuplicatePairRepository duplicatePairRepository;
    private final DuplicateReviewRepository duplicateReviewRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final DuplicatePairMapper duplicatePairMapper;
    private final EntityManager entityManager;

    public DuplicateReviewService(DuplicatePairRepository duplicatePairRepository,
                                  DuplicateReviewRepository duplicateReviewRepository,
                                  CustomerRepository customerRepository,
                                  ProductRepository productRepository,
                                  DuplicatePairMapper duplicatePairMapper,
                                  EntityManager entityManager) {
        this.duplicatePairRepository = duplicatePairRepository;
        this.duplicateReviewRepository = duplicateReviewRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.duplicatePairMapper = duplicatePairMapper;
        this.entityManager = entityManager;
    }

    public DuplicatePairDetailResponse get(long id) {
        return toDetail(requirePair(id));
    }

    /**
     * Appends a review and updates the pair status in one transaction. The pair
     * and review are refreshed so database-managed timestamps are returned.
     */
    @Transactional
    public DuplicateReviewSubmissionResponse submit(long id, DuplicateReviewRequest request) {
        DuplicatePair pair = requirePair(id);
        DuplicateStatus nextStatus =
                DuplicateReviewPolicy.nextStatus(pair.getStatus(), request.decision());

        DuplicateReview review = new DuplicateReview(
                id, request.reviewer(), request.decision(), request.comment());
        duplicateReviewRepository.saveAndFlush(review);

        pair.changeStatus(nextStatus);
        duplicatePairRepository.saveAndFlush(pair);

        // created_at/updated_at are database defaults/trigger values; refresh
        // so the response reflects what was actually committed.
        entityManager.refresh(review);
        entityManager.refresh(pair);

        return new DuplicateReviewSubmissionResponse(toDetail(pair), toResponse(review));
    }

    public PageResponse<DuplicateReviewResponse> listReviews(long id,
                                                             int page,
                                                             int size,
                                                             String sort) {
        requirePair(id);
        Pageable pageable = PaginationUtils.pageable(
                page, size, sort, REVIEW_SORTABLE, "createdAt,desc");
        Page<DuplicateReview> reviews =
                duplicateReviewRepository.findByDuplicatePairId(id, pageable);
        return PageResponse.from(reviews.map(this::toResponse));
    }

    private DuplicatePair requirePair(long id) {
        return duplicatePairRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Duplicate pair " + id + " was not found"));
    }

    private DuplicatePairDetailResponse toDetail(DuplicatePair pair) {
        Set<Long> customerIds = new HashSet<>();
        if (pair.getCustomerAId() != null) {
            customerIds.add(pair.getCustomerAId());
        }
        if (pair.getCustomerBId() != null) {
            customerIds.add(pair.getCustomerBId());
        }
        Set<Long> productIds = new HashSet<>();
        if (pair.getProductAId() != null) {
            productIds.add(pair.getProductAId());
        }
        if (pair.getProductBId() != null) {
            productIds.add(pair.getProductBId());
        }

        Map<Long, Customer> customers = new HashMap<>();
        if (!customerIds.isEmpty()) {
            customers = customerRepository.findAllById(customerIds).stream()
                    .collect(Collectors.toMap(Customer::getId, Function.identity()));
        }
        Map<Long, Product> products = new HashMap<>();
        if (!productIds.isEmpty()) {
            products = productRepository.findAllById(productIds).stream()
                    .collect(Collectors.toMap(Product::getId, Function.identity()));
        }

        return duplicatePairMapper.toDetailResponse(pair, customers, products);
    }

    private DuplicateReviewResponse toResponse(DuplicateReview review) {
        return new DuplicateReviewResponse(
                review.getId(),
                review.getDuplicatePairId(),
                review.getReviewer(),
                review.getDecision(),
                review.getComment(),
                review.getCreatedAt());
    }
}
