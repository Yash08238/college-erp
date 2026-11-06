package com.college.erp.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create/update payload for a department. {@code active} is optional on create (defaults true). */
public record DepartmentRequest(
        @NotBlank(message = "Code is required")
        @Size(max = 16, message = "Code must be at most 16 characters")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Code may contain letters, digits, underscore or dash")
        String code,

        @NotBlank(message = "Name is required")
        @Size(max = 120, message = "Name must be at most 120 characters")
        String name,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description,

        Boolean active) {
}
