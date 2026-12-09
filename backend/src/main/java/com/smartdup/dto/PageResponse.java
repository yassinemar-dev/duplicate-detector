package com.smartdup.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Stable pagination envelope used by every collection endpoint.
 */
@Schema(description = "One page of results")
public record PageResponse<T>(
        @Schema(description = "Items on this page") List<T> content,
        @Schema(description = "Zero-based page index", example = "0") int page,
        @Schema(description = "Requested page size", example = "20") int size,
        @Schema(description = "Total matching rows", example = "950") long totalElements,
        @Schema(description = "Total number of pages", example = "48") int totalPages,
        @Schema(description = "True when this is the first page", example = "true") boolean first,
        @Schema(description = "True when this is the last page", example = "false") boolean last,
        @Schema(description = "Applied sort, for example fullName,asc", example = "id,asc") String sort) {

    public static <T> PageResponse<T> from(org.springframework.data.domain.Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                page.getSort().isSorted() ? page.getSort().toString() : null);
    }
}
