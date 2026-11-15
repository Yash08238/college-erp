package com.college.erp.transfer.dto;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.Student;
import com.college.erp.transfer.domain.TransferRequest;
import com.college.erp.transfer.domain.TransferStatus;
import java.time.Instant;

/** Transfer request as returned to the frontend, with both sides resolved to readable labels. */
public record TransferResponse(
        Long id,
        Long studentId,
        String studentName,
        String enrollmentNumber,
        Long fromEnrollmentId,
        Long fromProgramId,
        String fromProgramName,
        Long fromCourseId,
        String fromCourseName,
        Long fromBatchId,
        String fromBatchName,
        Long fromSectionId,
        String fromSectionName,
        Long toBatchId,
        String toBatchName,
        Long toCourseId,
        String toCourseCode,
        String toCourseName,
        Long toSectionId,
        String toSectionName,
        String toAcademicYearCode,
        String reason,
        TransferStatus status,
        String decisionReason,
        Instant decidedAt,
        Long decidedById,
        String decidedByName,
        Long resultingEnrollmentId,
        String invoiceStubRef,
        Instant createdAt,
        Instant updatedAt) {

    public static TransferResponse from(TransferRequest request) {
        Student student = request.getStudent();
        Enrollment from = request.getFromEnrollment();
        Batch fromBatch = from.getBatch();
        Course fromCourse = fromBatch.getCourse();
        Section fromSection = from.getSection();
        Batch toBatch = request.getToBatch();
        Course toCourse = toBatch.getCourse();
        Section toSection = request.getToSection();
        AcademicYear toAcademicYear = toBatch.getAcademicYear();
        return new TransferResponse(
                request.getId(),
                student.getId(),
                student.getFullName(),
                student.getEnrollmentNumber(),
                from.getId(),
                from.getProgram().getId(),
                from.getProgram().getName(),
                fromCourse.getId(),
                fromCourse.getName(),
                fromBatch.getId(),
                fromBatch.getName(),
                fromSection.getId(),
                fromSection.getName(),
                toBatch.getId(),
                toBatch.getName(),
                toCourse.getId(),
                toCourse.getCode(),
                toCourse.getName(),
                toSection.getId(),
                toSection.getName(),
                toAcademicYear.getCode(),
                request.getReason(),
                request.getStatus(),
                request.getDecisionReason(),
                request.getDecidedAt(),
                request.getDecidedBy() != null ? request.getDecidedBy().getId() : null,
                request.getDecidedBy() != null ? request.getDecidedBy().getFullName() : null,
                request.getResultingEnrollment() != null
                        ? request.getResultingEnrollment().getId() : null,
                request.getInvoiceStubRef(),
                request.getCreatedAt(),
                request.getUpdatedAt());
    }
}
