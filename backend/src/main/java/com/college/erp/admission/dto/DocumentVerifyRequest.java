package com.college.erp.admission.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Payload for the verify action on a document. */
public record DocumentVerifyRequest(
        @NotNull(message = "Verification decision is required")
        Boolean verified,

        @Size(max = 400, message = "Remarks must be at most 400 characters")
        String remarks) {
}
