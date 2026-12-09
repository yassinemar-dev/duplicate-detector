package com.smartdup.service;

import com.smartdup.dto.DuplicatePairResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.entity.Product;
import com.smartdup.mapper.DuplicatePairMapper;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.ProductRepository;
import com.smartdup.util.PaginationUtils;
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
public class DuplicateService {

    private static final Set<String> SORTABLE = Set.of(
            "id", "similarity", "status", "createdAt", "updatedAt");

    private final DuplicatePairRepository duplicatePairRepository;
    private final CustomerRepository customerRepository;
    private final ProductRepository productRepository;
    private final DuplicatePairMapper duplicatePairMapper;

    public DuplicateService(DuplicatePairRepository duplicatePairRepository,
                            CustomerRepository customerRepository,
                            ProductRepository productRepository,
                            DuplicatePairMapper duplicatePairMapper) {
        this.duplicatePairRepository = duplicatePairRepository;
        this.customerRepository = customerRepository;
        this.productRepository = productRepository;
        this.duplicatePairMapper = duplicatePairMapper;
    }

    public PageResponse<DuplicatePairResponse> list(DuplicateStatus status, int page, int size, String sort) {
        Pageable pageable = PaginationUtils.pageable(page, size, sort, SORTABLE, "createdAt,desc");
        Page<DuplicatePair> pairs = status == null
                ? duplicatePairRepository.findAll(pageable)
                : duplicatePairRepository.findByStatus(status, pageable);

        Set<Long> customerIds = new HashSet<>();
        Set<Long> productIds = new HashSet<>();
        for (DuplicatePair pair : pairs.getContent()) {
            if (pair.getCustomerAId() != null) {
                customerIds.add(pair.getCustomerAId());
            }
            if (pair.getCustomerBId() != null) {
                customerIds.add(pair.getCustomerBId());
            }
            if (pair.getProductAId() != null) {
                productIds.add(pair.getProductAId());
            }
            if (pair.getProductBId() != null) {
                productIds.add(pair.getProductBId());
            }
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

        Map<Long, Customer> resolvedCustomers = customers;
        Map<Long, Product> resolvedProducts = products;
        return PageResponse.from(pairs.map(pair -> duplicatePairMapper.toResponse(pair, resolvedCustomers, resolvedProducts)));
    }
}
