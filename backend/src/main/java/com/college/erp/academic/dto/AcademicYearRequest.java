package com.college.erp.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Create/update payload for an academic year. {@code current} and {@code active} are optional;
 * {@code current} defaults to false and {@code active} to true.
 */
public record AcademicYearRequest(
        @NotBlank(message = "Code is required")
        @Size(max = 16, message = "Code must be at most 16 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Code may contain letters, digits, underscore or dash")
        String code,

        @NotNull(message = "Start date is required")
        LocalDate startDate,

        @NotNull(message = "End date is required")
        LocalDate endDate,

        Boolean current,

        Boolean active) {
}
