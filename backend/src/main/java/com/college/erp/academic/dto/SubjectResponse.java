package com.college.erp.academic.dto;

import com.college.erp.academic.domain.Subject;
import java.time.Instant;

public record SubjectResponse(
        Long id,
        Long courseId,
        String courseCode,
        String courseName,
        String code,
        String name,
        int credits,
        int semesterNumber,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static SubjectResponse from(Subject subject) {
        return new SubjectResponse(
                subject.getId(),
                subject.getCourse().getId(),
                subject.getCourse().getCode(),
                subject.getCourse().getName(),
                subject.getCode(),
                subject.getName(),
                subject.getCredits(),
                subject.getSemesterNumber(),
                subject.isActive(),
                subject.getCreatedAt(),
                subject.getUpdatedAt());
    }
}
