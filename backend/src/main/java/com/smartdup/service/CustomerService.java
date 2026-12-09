package com.smartdup.service;

import com.smartdup.dto.CustomerResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.mapper.CustomerMapper;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.util.PaginationUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private static final Set<String> SORTABLE = Set.of(
            "id", "fullName", "email", "city", "seedDuplicate", "originalId", "createdAt", "updatedAt");

    private final CustomerRepository customerRepository;
    private final CustomerMapper customerMapper;

    public CustomerService(CustomerRepository customerRepository, CustomerMapper customerMapper) {
        this.customerRepository = customerRepository;
        this.customerMapper = customerMapper;
    }

    public PageResponse<CustomerResponse> list(int page, int size, String sort) {
        Pageable pageable = PaginationUtils.pageable(page, size, sort, SORTABLE, "id,asc");
        return PageResponse.from(customerRepository.findAll(pageable).map(customerMapper::toResponse));
    }

    public CustomerResponse get(long id) {
        return customerRepository.findById(id)
                .map(customerMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Customer " + id + " was not found"));
    }
}
