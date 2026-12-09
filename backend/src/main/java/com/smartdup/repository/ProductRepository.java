package com.smartdup.repository;

import com.smartdup.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {

    long countByActiveTrue();
}
