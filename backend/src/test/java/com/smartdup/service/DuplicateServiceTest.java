package com.smartdup.service;

import com.smartdup.dto.DuplicatePairResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.Customer;
import com.smartdup.entity.DuplicatePair;
import com.smartdup.entity.DuplicateStatus;
import com.smartdup.mapper.CustomerMapper;
import com.smartdup.mapper.DuplicatePairMapper;
import com.smartdup.mapper.ProductMapper;
import com.smartdup.repository.CustomerRepository;
import com.smartdup.repository.DuplicatePairRepository;
import com.smartdup.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DuplicateServiceTest {

    @Mock
    private DuplicatePairRepository duplicatePairRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private ProductRepository productRepository;

    private DuplicateService duplicateService;

    @BeforeEach
    void setUp() {
        duplicateService = new DuplicateService(
                duplicatePairRepository,
                customerRepository,
                productRepository,
                new DuplicatePairMapper(new CustomerMapper(), new ProductMapper()));
    }

    @Test
    void resolvesBothCustomerSidesOfAPair() {
        Customer first = customer(1L, "Lucie Marie", false, null);
        Customer second = customer(2L, "Lucie Marié", true, 1L);
        DuplicatePair pair = pair(10L, 1L, 2L, 0.94);

        when(duplicatePairRepository.findByStatus(eq(DuplicateStatus.PENDING), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(pair)));
        when(customerRepository.findAllById(Set.of(1L, 2L)))
                .thenReturn(List.of(first, second));

        PageResponse<DuplicatePairResponse> page =
                duplicateService.list(DuplicateStatus.PENDING, 0, 20, null);

        assertThat(page.content()).hasSize(1);
        DuplicatePairResponse response = page.content().get(0);
        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.type()).isEqualTo("CUSTOMER");
        assertThat(response.customerA().fullName()).isEqualTo("Lucie Marie");
        assertThat(response.customerB().fullName()).isEqualTo("Lucie Marié");
        assertThat(response.customerB().seedDuplicate()).isTrue();
        assertThat(response.productA()).isNull();
        assertThat(response.similarity()).isEqualTo(0.94);
        assertThat(response.status()).isEqualTo(DuplicateStatus.PENDING);
    }

    private static Customer customer(long id, String name, boolean seedDuplicate, Long originalId) {
        Customer customer = new Customer(name, name.toLowerCase().replace(' ', '.') + "@example.fr",
                "0600000000", "1 rue A", "Paris", seedDuplicate, originalId);
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private static DuplicatePair pair(long id, long customerA, long customerB, double similarity) {
        DuplicatePair pair = new DuplicatePair(customerA, customerB, null, null,
                similarity, DuplicateStatus.PENDING);
        ReflectionTestUtils.setField(pair, "id", id);
        return pair;
    }
}
