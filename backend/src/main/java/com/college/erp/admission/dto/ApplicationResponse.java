package com.college.erp.admission.dto;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Section;
import com.college.erp.admission.domain.AdmissionApplication;
import com.college.erp.admission.domain.ApplicationStatus;
import java.time.Instant;
import java.time.LocalDate;

/** Application row as returned to the frontend, with resolved reference labels. */
public record ApplicationResponse(
        Long id,
        String applicationNumber,
        String fullName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        String address,
        Long academicYearId,
        String academicYearCode,
        Long programId,
        String programName,
        Long batchId,
        String batchName,
        Long sectionId,
        String sectionName,
        ApplicationStatus status,
        String decisionReason,
        Instant decidedAt,
        Long decidedById,
        String decidedByName,
        Instant createdAt,
        Instant updatedAt) {

    public static ApplicationResponse from(AdmissionApplication application) {
        AcademicYear academicYear = application.getAcademicYear();
        Program program = application.getProgram();
        Batch batch = application.getBatch();
        Section section = application.getSection();
        return new ApplicationResponse(
                application.getId(),
                application.getApplicationNumber(),
                application.getFullName(),
                application.getEmail(),
                application.getPhone(),
                application.getDateOfBirth(),
                application.getAddress(),
                academicYear.getId(),
                academicYear.getCode(),
                program.getId(),
                program.getName(),
                batch.getId(),
                batch.getName(),
                section.getId(),
                section.getName(),
                application.getStatus(),
                application.getDecisionReason(),
                application.getDecidedAt(),
                application.getDecidedBy() != null ? application.getDecidedBy().getId() : null,
                application.getDecidedBy() != null ? application.getDecidedBy().getFullName() : null,
                application.getCreatedAt(),
                application.getUpdatedAt());
    }
}
