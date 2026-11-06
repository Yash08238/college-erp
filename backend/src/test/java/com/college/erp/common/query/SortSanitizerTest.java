package com.college.erp.common.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.college.erp.common.exception.InvalidRequestException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class SortSanitizerTest {

    private static final Set<String> ALLOWED = Set.of("name", "code", "createdAt");

    @Test
    void returnsFallbackWhenSortIsAbsent() {
        Sort fallback = Sort.by("name").ascending();
        assertThat(SortSanitizer.sanitize(null, fallback, ALLOWED)).isEqualTo(fallback);
        assertThat(SortSanitizer.sanitize("   ", fallback, ALLOWED)).isEqualTo(fallback);
    }

    @Test
    void parsesFieldAndDirection() {
        Sort sort = SortSanitizer.sanitize("name:desc;code:asc", Sort.unsorted(), ALLOWED);
        assertThat(sort.getOrderFor("name")).isNotNull();
        assertThat(sort.getOrderFor("name").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(sort.getOrderFor("code").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void defaultsToAscendingWhenDirectionIsOmitted() {
        Sort sort = SortSanitizer.sanitize("createdAt", Sort.unsorted(), ALLOWED);
        assertThat(sort.getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void rejectsPropertyOutsideWhitelist() {
        assertThatThrownBy(() -> SortSanitizer.sanitize("passwordHash", Sort.unsorted(), ALLOWED))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Cannot sort by");
    }

    @Test
    void rejectsUnknownDirection() {
        assertThatThrownBy(() -> SortSanitizer.sanitize("name:sideways", Sort.unsorted(), ALLOWED))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("asc");
    }

    @Test
    void capsNumberOfSortTerms() {
        Sort sort = SortSanitizer.sanitize("name:asc;code:asc;createdAt:asc;name:desc",
                Sort.unsorted(), ALLOWED);
        assertThat(sort.stream().count()).isLessThanOrEqualTo(3);
    }
}
