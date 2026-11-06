package com.college.erp.academic.dto;

import com.college.erp.academic.domain.FacultySubjectAssignment;
import java.time.Instant;

public record FacultySubjectAssignmentResponse(
        Long id,
        Long facultyUserId,
        String facultyName,
        Long subjectId,
        String subjectCode,
        String subjectName,
        Long academicYearId,
        String academicYearCode,
        Long sectionId,
        String sectionName,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static FacultySubjectAssignmentResponse from(FacultySubjectAssignment assignment) {
        return new FacultySubjectAssignmentResponse(
                assignment.getId(),
                assignment.getFaculty().getId(),
                assignment.getFaculty().getFullName(),
                assignment.getSubject().getId(),
                assignment.getSubject().getCode(),
                assignment.getSubject().getName(),
                assignment.getAcademicYear().getId(),
                assignment.getAcademicYear().getCode(),
                assignment.getSection().getId(),
                assignment.getSection().getName(),
                assignment.isActive(),
                assignment.getCreatedAt(),
                assignment.getUpdatedAt());
    }
}
