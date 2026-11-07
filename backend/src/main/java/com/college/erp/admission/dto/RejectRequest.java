package com.college.erp.admission.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Rejection payload: the reason is mandatory and stored on the application. */
public record RejectRequest(
        @NotBlank(message = "Rejection reason is required")
        @Size(max = 400, message = "Rejection reason must be at most 400 characters")
        String reason) {
}
