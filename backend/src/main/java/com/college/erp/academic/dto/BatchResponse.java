package com.college.erp.academic.dto;

import com.college.erp.academic.domain.Batch;
import java.time.Instant;

public record BatchResponse(
        Long id,
        Long courseId,
        String courseCode,
        String courseName,
        Long academicYearId,
        String academicYearCode,
        String name,
        int seatLimit,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static BatchResponse from(Batch batch) {
        return new BatchResponse(
                batch.getId(),
                batch.getCourse().getId(),
                batch.getCourse().getCode(),
                batch.getCourse().getName(),
                batch.getAcademicYear().getId(),
                batch.getAcademicYear().getCode(),
                batch.getName(),
                batch.getSeatLimit(),
                batch.isActive(),
                batch.getCreatedAt(),
                batch.getUpdatedAt());
    }
}
