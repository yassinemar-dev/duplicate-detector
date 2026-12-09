package com.smartdup.duplicatepersistence;

import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Repository behaviour against the real PostgreSQL schema. All writes are
 * rolled back, so the 950 development customers and pair counts are untouched.
 */
@SpringBootTest
@Transactional
class DuplicatePairRepositoryIntegrationTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private DuplicatePairRepository duplicatePairRepository;

    @Test
    void canonicalExistenceCheckMatchesBothDirections() {
        Customer first = customer("Pair First");
        Customer second = customer("Pair Second");

        duplicatePairRepository.saveAndFlush(new DuplicatePair(
                first.getId(), second.getId(), null, null, 0.91, DuplicateStatus.PENDING));

        assertThat(duplicatePairRepository.existsByCanonicalCustomerPair(
                first.getId(), second.getId())).isTrue();
        assertThat(duplicatePairRepository.existsByCanonicalCustomerPair(
                second.getId(), first.getId())).isTrue();
        assertThat(duplicatePairRepository.existsByCanonicalCustomerPair(
                first.getId(), 999_999L)).isFalse();
    }

    @Test
    void databaseRejectsReversedDuplicate() {
        Customer first = customer("Reversed First");
        Customer second = customer("Reversed Second");

        duplicatePairRepository.saveAndFlush(new DuplicatePair(
                first.getId(), second.getId(), null, null, 0.91, DuplicateStatus.PENDING));

        assertThatThrownBy(() -> duplicatePairRepository.saveAndFlush(new DuplicatePair(
                second.getId(), first.getId(), null, null, 0.92, DuplicateStatus.PENDING)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseRejectsSelfPair() {
        Customer customer = customer("Self Pair");

        assertThatThrownBy(() -> duplicatePairRepository.saveAndFlush(new DuplicatePair(
                customer.getId(), customer.getId(), null, null, 0.95, DuplicateStatus.PENDING)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Customer customer(String fullName) {
        String unique = UUID.randomUUID().toString().substring(0, 8);
        return customerRepository.saveAndFlush(new Customer(
                fullName,
                unique + "@example.test",
                "0600000000",
                "1 rue de Test",
                "Casablanca",
                false,
                null));
    }
}
