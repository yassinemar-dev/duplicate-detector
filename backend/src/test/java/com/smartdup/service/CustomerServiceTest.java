package com.smartdup.service;

import com.smartdup.dto.CustomerResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.entity.Customer;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.mapper.CustomerMapper;
import com.smartdup.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerMapper customerMapper;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void listMapsPageAndUsesDefaultSort() {
        Customer customer = new Customer("Alice Martin", "alice@example.fr",
                "0600000000", "1 rue A", "Paris", false, null);
        CustomerResponse response = response(1L, "Alice Martin");
        when(customerRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(customer), PageRequest.of(0, 20), 1));
        when(customerMapper.toResponse(customer)).thenReturn(response);

        PageResponse<CustomerResponse> page = customerService.list(0, 20, null);

        assertThat(page.content()).containsExactly(response);
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.first()).isTrue();

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(customerRepository).findAll(captor.capture());
        assertThat(captor.getValue().getSort().getOrderFor("id")).isNotNull();
    }

    @Test
    void getReturnsMappedCustomer() {
        Customer customer = new Customer("Alice Martin", "alice@example.fr",
                "0600000000", "1 rue A", "Paris", false, null);
        when(customerRepository.findById(1L)).thenReturn(Optional.of(customer));
        when(customerMapper.toResponse(customer)).thenReturn(response(1L, "Alice Martin"));

        CustomerResponse result = customerService.get(1L);

        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.fullName()).isEqualTo("Alice Martin");
    }

    @Test
    void getThrowsWhenCustomerDoesNotExist() {
        when(customerRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customerService.get(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");
    }

    private static CustomerResponse response(long id, String name) {
        OffsetDateTime now = OffsetDateTime.parse("2026-11-03T14:00:00Z");
        return new CustomerResponse(id, name, "alice@example.fr", "0600000000",
                "1 rue A", "Paris", false, null, now, now);
    }
}
