package com.college.erp.academic.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update payload for a programme. {@code degreeLevel} must be UG, PG, DIPLOMA or CERTIFICATE. */
public record ProgramRequest(
        @NotNull(message = "Department is required")
        Long departmentId,

        @NotBlank(message = "Code is required")
        @Size(max = 16, message = "Code must be at most 16 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Code may contain letters, digits, underscore or dash")
        String code,

        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        String name,

        @NotBlank(message = "Degree level is required")
        @Size(max = 16, message = "Degree level must be at most 16 characters")
        String degreeLevel,

        @NotNull(message = "Duration in years is required")
        @Min(value = 1, message = "Duration must be between 1 and 6 years")
        @Max(value = 6, message = "Duration must be between 1 and 6 years")
        Integer durationYears,

        Boolean active) {
}
