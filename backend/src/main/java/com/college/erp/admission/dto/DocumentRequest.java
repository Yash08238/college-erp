package com.college.erp.admission.dto;

import com.college.erp.admission.domain.DocumentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Payload to add a checklist item to an application. */
public record DocumentRequest(
        @NotNull(message = "Document type is required")
        DocumentType documentType,

        @NotBlank(message = "File reference is required")
        @Size(max = 200, message = "File reference must be at most 200 characters")
        String fileReference,

        @Size(max = 400, message = "Remarks must be at most 400 characters")
        String remarks) {
}
