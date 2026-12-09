package com.smartdup.controller;

import com.smartdup.dto.CustomerResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.exception.ResourceNotFoundException;
import com.smartdup.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CustomerController.class)
class CustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CustomerService customerService;

    @Test
    void listReturnsPagedCustomers() throws Exception {
        CustomerResponse customer = customerResponse(1L, "Alice Martin");
        PageResponse<CustomerResponse> page = new PageResponse<>(
                List.of(customer), 0, 20, 1, 1, true, true, "id: ASC");
        when(customerService.list(0, 20, null)).thenReturn(page);

        mockMvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Alice Martin"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.first").value(true));
    }

    @Test
    void getReturnsCustomer() throws Exception {
        when(customerService.get(1L)).thenReturn(customerResponse(1L, "Alice Martin"));

        mockMvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.fullName").value("Alice Martin"));
    }

    @Test
    void getReturnsProblemDetailWhenMissing() throws Exception {
        when(customerService.get(999L))
                .thenThrow(new ResourceNotFoundException("Customer 999 was not found"));

        mockMvc.perform(get("/api/customers/999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.detail").value("Customer 999 was not found"))
                .andExpect(jsonPath("$.path").value("/api/customers/999"));
    }

    @Test
    void listRejectsOutOfRangePageSize() throws Exception {
        mockMvc.perform(get("/api/customers?size=500"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Validation failed"));
    }

    @Test
    void listRejectsUnsupportedSortField() throws Exception {
        when(customerService.list(0, 20, "password,asc"))
                .thenThrow(new com.smartdup.exception.BadRequestException("Unsupported sort field: password"));

        mockMvc.perform(get("/api/customers?sort=password,asc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    private static CustomerResponse customerResponse(long id, String fullName) {
        OffsetDateTime now = OffsetDateTime.parse("2026-11-03T14:00:00Z");
        return new CustomerResponse(id, fullName, "alice@example.fr", "0600000000",
                "1 rue A", "Paris", false, null, now, now);
    }
}
