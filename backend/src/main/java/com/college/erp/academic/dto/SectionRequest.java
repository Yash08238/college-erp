package com.college.erp.academic.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Create/update payload for a section. */
public record SectionRequest(
        @NotNull(message = "Batch is required")
        Long batchId,

        @NotBlank(message = "Name is required")
        @Size(max = 64, message = "Name must be at most 64 characters")
        String name,

        @NotNull(message = "Seat limit is required")
        @Min(value = 1, message = "Seat limit must be greater than 0")
        Integer seatLimit,

        Boolean active) {
}
