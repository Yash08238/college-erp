package com.college.erp.transfer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A student's transfer request: where to go and why. */
public record TransferRequestInput(
        @NotNull(message = "Target batch is required")
        Long toBatchId,

        @NotNull(message = "Target section is required")
        Long toSectionId,

        @NotBlank(message = "A reason is required")
        @Size(max = 400, message = "Reason must be at most 400 characters")
        String reason) {
}
