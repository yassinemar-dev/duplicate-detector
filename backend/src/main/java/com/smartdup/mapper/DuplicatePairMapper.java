package com.smartdup.mapper;

import com.smartdup.dto.DuplicatePairResponse;
import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.Product;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class DuplicatePairMapper {

    private final CustomerMapper customerMapper;
    private final ProductMapper productMapper;

    public DuplicatePairMapper(CustomerMapper customerMapper, ProductMapper productMapper) {
        this.customerMapper = customerMapper;
        this.productMapper = productMapper;
    }

    public DuplicatePairResponse toResponse(DuplicatePair pair,
                                            Map<Long, Customer> customers,
                                            Map<Long, Product> products) {
        boolean customerPair = pair.isCustomerPair();
        return new DuplicatePairResponse(
                pair.getId(),
                customerPair ? "CUSTOMER" : "PRODUCT",
                customerPair ? summary(customers.get(pair.getCustomerAId())) : null,
                customerPair ? summary(customers.get(pair.getCustomerBId())) : null,
                customerPair ? null : productSummary(products.get(pair.getProductAId())),
                customerPair ? null : productSummary(products.get(pair.getProductBId())),
                pair.getSimilarity(),
                pair.getStatus(),
                pair.getCreatedAt(),
                pair.getUpdatedAt());
    }

    private com.smartdup.dto.CustomerSummary summary(Customer customer) {
        return customer == null ? null : customerMapper.toSummary(customer);
    }

    private com.smartdup.dto.ProductSummary productSummary(Product product) {
        return product == null ? null : productMapper.toSummary(product);
    }
}
