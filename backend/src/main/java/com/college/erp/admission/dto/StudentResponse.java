package com.college.erp.admission.dto;

import com.college.erp.admission.domain.Student;
import com.college.erp.admission.domain.StudentStatus;
import java.time.Instant;

/** Student profile row (enrollment snapshot lives in EnrollmentResponse). */
public record StudentResponse(
        Long id,
        Long userId,
        String username,
        String fullName,
        String enrollmentNumber,
        StudentStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static StudentResponse from(Student student) {
        return new StudentResponse(
                student.getId(),
                student.getUser().getId(),
                student.getUser().getUsername(),
                student.getFullName(),
                student.getEnrollmentNumber(),
                student.getStatus(),
                student.getCreatedAt(),
                student.getUpdatedAt());
    }
}
