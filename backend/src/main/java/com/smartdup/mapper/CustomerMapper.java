package com.smartdup.mapper;

import com.smartdup.dto.CustomerResponse;
import com.smartdup.dto.CustomerSummary;
import com.smartdup.entity.Customer;
import org.springframework.stereotype.Component;

@Component
public class CustomerMapper {

    public CustomerResponse toResponse(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getAddress(),
                customer.getCity(),
                customer.isSeedDuplicate(),
                customer.getOriginalId(),
                customer.getCreatedAt(),
                customer.getUpdatedAt());
    }

    public CustomerSummary toSummary(Customer customer) {
        return new CustomerSummary(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getCity(),
                customer.isSeedDuplicate(),
                customer.getOriginalId());
    }
}
