package com.smartdup.repository;

import com.smartdup.entity.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    long countBySeedDuplicateTrue();

    long countBySeedDuplicateFalse();
}
