package com.smartdup.util;

import com.smartdup.exception.BadRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PaginationUtilsTest {

    private static final Set<String> ALLOWED = Set.of("id", "fullName", "createdAt");

    @Test
    void usesDefaultSortWhenSortIsMissing() {
        Pageable pageable = PaginationUtils.pageable(0, 20, null, ALLOWED, "id,asc");

        assertThat(pageable.getPageNumber()).isZero();
        assertThat(pageable.getPageSize()).isEqualTo(20);
        assertThat(pageable.getSort().getOrderFor("id")).isNotNull();
        assertThat(pageable.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void acceptsWhitelistedFieldAndDirection() {
        Pageable pageable = PaginationUtils.pageable(2, 50, "createdAt,desc", ALLOWED, "id,asc");

        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(50);
        assertThat(pageable.getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void rejectsUnsupportedField() {
        assertThatThrownBy(() -> PaginationUtils.pageable(0, 20, "password,asc", ALLOWED, "id,asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported sort field");
    }

    @Test
    void rejectsInvalidDirection() {
        assertThatThrownBy(() -> PaginationUtils.pageable(0, 20, "id,sideways", ALLOWED, "id,asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Invalid sort direction");
    }

    @Test
    void rejectsPageSizeOutsideLimits() {
        assertThatThrownBy(() -> PaginationUtils.pageable(0, 0, null, ALLOWED, "id,asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("size must be between");
        assertThatThrownBy(() -> PaginationUtils.pageable(0, 101, null, ALLOWED, "id,asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("size must be between");
    }

    @Test
    void rejectsNegativePage() {
        assertThatThrownBy(() -> PaginationUtils.pageable(-1, 20, null, ALLOWED, "id,asc"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("page must be");
    }
}
