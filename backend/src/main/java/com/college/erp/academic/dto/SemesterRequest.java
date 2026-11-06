package com.college.erp.academic.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Create/update payload for a semester. */
public record SemesterRequest(
        @NotNull(message = "Course is required")
        Long courseId,

        @NotNull(message = "Semester number is required")
        @Min(value = 1, message = "Semester number must be greater than 0")
        Integer number,

        @NotBlank(message = "Name is required")
        @Size(max = 64, message = "Name must be at most 64 characters")
        String name,

        Boolean active) {
}
