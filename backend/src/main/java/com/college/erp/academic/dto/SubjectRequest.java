package com.college.erp.academic.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update payload for a subject. */
public record SubjectRequest(
        @NotNull(message = "Course is required")
        Long courseId,

        @NotBlank(message = "Code is required")
        @Size(max = 16, message = "Code must be at most 16 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Code may contain letters, digits, underscore or dash")
        String code,

        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        String name,

        @NotNull(message = "Credits are required")
        @Min(value = 1, message = "Credits must be between 1 and 20")
        @Max(value = 20, message = "Credits must be between 1 and 20")
        Integer credits,

        @NotNull(message = "Semester number is required")
        @Min(value = 1, message = "Semester number must be greater than 0")
        Integer semesterNumber,

        Boolean active) {
}
