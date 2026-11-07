package com.college.erp.admission.dto;

/**
 * Response of a successful approval. Shown once: the temporary password is BCrypt-hashed
 * on storage and never logged or persisted in plaintext.
 */
public record ApprovalResponse(
        Long applicationId,
        String applicationNumber,
        Long studentId,
        Long userId,
        String enrollmentNumber,
        String username,
        String temporaryPassword) {
}
