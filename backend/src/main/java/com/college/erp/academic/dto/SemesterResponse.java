package com.college.erp.academic.dto;

import com.college.erp.academic.domain.Semester;
import java.time.Instant;

public record SemesterResponse(
        Long id,
        Long courseId,
        String courseCode,
        String courseName,
        int number,
        String name,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static SemesterResponse from(Semester semester) {
        return new SemesterResponse(
                semester.getId(),
                semester.getCourse().getId(),
                semester.getCourse().getCode(),
                semester.getCourse().getName(),
                semester.getNumber(),
                semester.getName(),
                semester.isActive(),
                semester.getCreatedAt(),
                semester.getUpdatedAt());
    }
}
