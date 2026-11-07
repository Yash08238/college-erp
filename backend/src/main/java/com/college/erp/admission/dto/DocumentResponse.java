package com.college.erp.admission.dto;

import com.college.erp.admission.domain.AdmissionDocument;
import com.college.erp.admission.domain.DocumentType;
import java.time.Instant;

/** Checklist item as returned to the frontend. */
public record DocumentResponse(
        Long id,
        Long applicationId,
        DocumentType documentType,
        String fileReference,
        String remarks,
        boolean verified,
        Long verifiedById,
        String verifiedByName,
        Instant verifiedAt,
        Instant createdAt) {

    public static DocumentResponse from(AdmissionDocument document) {
        return new DocumentResponse(
                document.getId(),
                document.getApplication().getId(),
                document.getDocumentType(),
                document.getFileReference(),
                document.getRemarks(),
                document.isVerified(),
                document.getVerifiedBy() != null ? document.getVerifiedBy().getId() : null,
                document.getVerifiedBy() != null ? document.getVerifiedBy().getFullName() : null,
                document.getVerifiedAt(),
                document.getCreatedAt());
    }
}
