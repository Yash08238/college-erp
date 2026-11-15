package com.college.erp.transfer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A rejection must carry a reason the student can act on. */
public record TransferRejectRequest(
        @NotBlank(message = "A rejection reason is required")
        @Size(max = 400, message = "Reason must be at most 400 characters")
        String reason) {
}
