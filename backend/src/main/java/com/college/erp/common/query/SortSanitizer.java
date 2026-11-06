package com.college.erp.common.query;

import com.college.erp.common.exception.InvalidRequestException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Sort;

/**
 * Whitelist-based sort parsing. Client-supplied sort keys never reach the persistence layer
 * directly, which prevents both injection-style abuse and opaque 500s from unknown properties.
 *
 * <p>Accepted syntax: {@code field:asc;otherField:desc}. Direction defaults to {@code asc}.
 */
public final class SortSanitizer {

    private static final int MAX_SORT_TERMS = 3;

    private SortSanitizer() {
    }

    public static Sort sanitize(String rawSort, Sort fallback, Set<String> allowedProperties) {
        if (rawSort == null || rawSort.isBlank()) {
            return fallback;
        }
        List<Sort.Order> orders = new ArrayList<>();
        for (String term : rawSort.split(";")) {
            String trimmed = term.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] parts = trimmed.split(":");
            if (parts.length > 2) {
                throw new InvalidRequestException("Sort term must look like 'field' or 'field:asc|desc'");
            }
            String property = parts[0].trim();
            if (!allowedProperties.contains(property)) {
                throw new InvalidRequestException(
                        "Cannot sort by '" + property + "'. Allowed: " + String.join(", ", allowedProperties));
            }
            boolean descending = parts.length == 2 && "desc".equalsIgnoreCase(parts[1].trim());
            if (parts.length == 2 && !descending && !"asc".equalsIgnoreCase(parts[1].trim())) {
                throw new InvalidRequestException("Sort direction must be 'asc' or 'desc'");
            }
            orders.add(descending ? Sort.Order.desc(property) : Sort.Order.asc(property));
            if (orders.size() >= MAX_SORT_TERMS) {
                break;
            }
        }
        return orders.isEmpty() ? fallback : Sort.by(orders);
    }
}
