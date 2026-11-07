package com.college.erp.admission.dto;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Section;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import java.time.Instant;

/** Enrollment row with resolved cohort labels. */
public record EnrollmentResponse(
        Long id,
        Long studentId,
        String enrollmentNumber,
        Long programId,
        String programName,
        Long batchId,
        String batchName,
        Long sectionId,
        String sectionName,
        Long academicYearId,
        String academicYearCode,
        EnrollmentStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static EnrollmentResponse from(Enrollment enrollment) {
        Program program = enrollment.getProgram();
        Batch batch = enrollment.getBatch();
        Section section = enrollment.getSection();
        AcademicYear academicYear = enrollment.getAcademicYear();
        return new EnrollmentResponse(
                enrollment.getId(),
                enrollment.getStudent().getId(),
                enrollment.getStudent().getEnrollmentNumber(),
                program.getId(),
                program.getName(),
                batch.getId(),
                batch.getName(),
                section.getId(),
                section.getName(),
                academicYear.getId(),
                academicYear.getCode(),
                enrollment.getStatus(),
                enrollment.getCreatedAt(),
                enrollment.getUpdatedAt());
    }
}
