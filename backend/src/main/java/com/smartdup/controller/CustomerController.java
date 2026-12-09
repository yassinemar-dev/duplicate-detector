package com.smartdup.controller;

import com.smartdup.dto.CustomerResponse;
import com.smartdup.dto.PageResponse;
import com.smartdup.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customers")
@Validated
@Tag(name = "Customers", description = "Read access to the existing customer dataset")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    @Operation(
            summary = "List customers",
            description = """
                    Returns a paginated, sortable list of customer records.
                    Allowed sort fields: id, fullName, email, city, seedDuplicate, originalId,
                    createdAt, updatedAt. Sort format is 'field,asc|desc'.
                    """)
    @ApiResponse(responseCode = "200", description = "Customers page",
            content = @Content(examples = @ExampleObject(name = "customerPage", value = """
                    {
                      "content": [
                        {
                          "id": 1,
                          "fullName": "Alexandrie Renault",
                          "email": "alexandrie.renault@example.fr",
                          "phone": "+33612345678",
                          "address": "12 rue de la Paix",
                          "city": "Paris",
                          "seedDuplicate": false,
                          "originalId": null,
                          "createdAt": "2026-11-03T14:00:00Z",
                          "updatedAt": "2026-11-03T14:00:00Z"
                        }
                      ],
                      "page": 0,
                      "size": 20,
                      "totalElements": 950,
                      "totalPages": 48,
                      "first": true,
                      "last": false,
                      "sort": "id: ASC"
                    }
                    """)))
    @ApiResponse(responseCode = "400", description = "Invalid pagination or sort parameter")
    public PageResponse<CustomerResponse> list(
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1-100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Sort expression, for example fullName,asc", example = "id,asc")
            @RequestParam(required = false) String sort) {
        return customerService.list(page, size, sort);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one customer", description = "Returns a single customer by identifier.")
    @ApiResponse(responseCode = "200", description = "Customer found",
            content = @Content(examples = @ExampleObject(name = "customer", value = """
                    {
                      "id": 42,
                      "fullName": "Gabriel Poirier",
                      "email": "gabriel.poirier@example.fr",
                      "phone": "0612345678",
                      "address": "8 avenue Victor Hugo",
                      "city": "Lyon",
                      "seedDuplicate": false,
                      "originalId": null,
                      "createdAt": "2026-11-03T14:00:00Z",
                      "updatedAt": "2026-11-03T14:00:00Z"
                    }
                    """)))
    @ApiResponse(responseCode = "404", description = "Customer does not exist")
    public CustomerResponse get(@Parameter(description = "Customer id", example = "42")
                                @PathVariable @Min(1) long id) {
        return customerService.get(id);
    }
}
