package com.college.erp.academic.dto;

import com.college.erp.academic.domain.Course;
import java.time.Instant;

public record CourseResponse(
        Long id,
        Long programId,
        String programCode,
        String programName,
        String code,
        String name,
        int semesterCount,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static CourseResponse from(Course course) {
        return new CourseResponse(
                course.getId(),
                course.getProgram().getId(),
                course.getProgram().getCode(),
                course.getProgram().getName(),
                course.getCode(),
                course.getName(),
                course.getSemesterCount(),
                course.isActive(),
                course.getCreatedAt(),
                course.getUpdatedAt());
    }
}
