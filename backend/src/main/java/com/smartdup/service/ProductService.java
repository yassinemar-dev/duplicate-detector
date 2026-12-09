package com.smartdup.service;

import com.smartdup.dto.PageResponse;
import com.smartdup.dto.ProductResponse;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.mapper.ProductMapper;
import com.smartdup.repository.ProductRepository;
import com.smartdup.util.PaginationUtils;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private static final Set<String> SORTABLE = Set.of(
            "id", "sku", "name", "brand", "category", "price", "currency", "active", "createdAt", "updatedAt");

    private final ProductRepository productRepository;
    private final ProductMapper productMapper;

    public ProductService(ProductRepository productRepository, ProductMapper productMapper) {
        this.productRepository = productRepository;
        this.productMapper = productMapper;
    }

    public PageResponse<ProductResponse> list(int page, int size, String sort) {
        Pageable pageable = PaginationUtils.pageable(page, size, sort, SORTABLE, "id,asc");
        return PageResponse.from(productRepository.findAll(pageable).map(productMapper::toResponse));
    }

    public ProductResponse get(long id) {
        return productRepository.findById(id)
                .map(productMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Product " + id + " was not found"));
    }
}
