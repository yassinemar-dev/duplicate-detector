package com.smartdup.controller;

import com.smartdup.dto.PageResponse;
import com.smartdup.dto.ProductResponse;
import com.smartdup.service.ProductService;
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
@RequestMapping("/api/products")
@Validated
@Tag(name = "Products", description = "Future product-catalogue extension point")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping
    @Operation(
            summary = "List products",
            description = """
                    Returns a paginated, sortable list of products. The table exists for the
                    future product-duplicate feature and is currently empty.
                    Allowed sort fields: id, sku, name, brand, category, price, currency,
                    active, createdAt, updatedAt.
                    """)
    @ApiResponse(responseCode = "200", description = "Products page",
            content = @Content(examples = @ExampleObject(name = "emptyProductPage", value = """
                    {
                      "content": [],
                      "page": 0,
                      "size": 20,
                      "totalElements": 0,
                      "totalPages": 0,
                      "first": true,
                      "last": true,
                      "sort": "id: ASC"
                    }
                    """)))
    @ApiResponse(responseCode = "400", description = "Invalid pagination or sort parameter")
    public PageResponse<ProductResponse> list(
            @Parameter(description = "Zero-based page index", example = "0")
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @Parameter(description = "Page size, 1-100", example = "20")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @Parameter(description = "Sort expression, for example name,asc", example = "id,asc")
            @RequestParam(required = false) String sort) {
        return productService.list(page, size, sort);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one product", description = "Returns a single product by identifier.")
    @ApiResponse(responseCode = "200", description = "Product found")
    @ApiResponse(responseCode = "404", description = "Product does not exist")
    public ProductResponse get(@Parameter(description = "Product id", example = "1")
                               @PathVariable @Min(1) long id) {
        return productService.get(id);
    }
}
