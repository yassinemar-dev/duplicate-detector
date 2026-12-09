package com.smartdup.util;

import com.smartdup.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Creates a safe {@link Pageable} from request parameters. Sort fields are
 * checked against an explicit allow-list so clients cannot sort by arbitrary
 * entity properties.
 */
public final class PaginationUtils {

    public static final int MAX_PAGE_SIZE = 100;
    private static final Pattern SAFE_FIELD = Pattern.compile("[A-Za-z][A-Za-z0-9]*");

    private PaginationUtils() {
    }

    public static Pageable pageable(int page,
                                    int size,
                                    String sort,
                                    Set<String> allowedFields,
                                    String defaultSort) {
        if (page < 0) {
            throw new BadRequestException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BadRequestException("size must be between 1 and " + MAX_PAGE_SIZE);
        }

        String requested = (sort == null || sort.isBlank()) ? defaultSort : sort.trim();
        String[] parts = requested.split(",", -1);
        if (parts.length > 2) {
            throw new BadRequestException("Invalid sort parameter. Expected 'field,asc|desc'.");
        }

        String field = parts[0].trim();
        if (!SAFE_FIELD.matcher(field).matches()) {
            throw new BadRequestException("Invalid sort field: " + field);
        }
        if (!allowedFields.contains(field)) {
            throw new BadRequestException(
                    "Unsupported sort field: " + field + ". Allowed fields: "
                            + String.join(", ", new TreeSet<>(allowedFields)));
        }

        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            try {
                direction = Sort.Direction.fromString(parts[1].trim());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("Invalid sort direction: " + parts[1].trim()
                        + ". Expected 'asc' or 'desc'.");
            }
        }

        return PageRequest.of(page, size, Sort.by(direction, field));
    }
}
