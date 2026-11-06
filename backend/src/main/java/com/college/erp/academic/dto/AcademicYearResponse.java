package com.college.erp.academic.dto;

import com.college.erp.academic.domain.AcademicYear;
import java.time.Instant;
import java.time.LocalDate;

public record AcademicYearResponse(
        Long id,
        String code,
        LocalDate startDate,
        LocalDate endDate,
        boolean current,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static AcademicYearResponse from(AcademicYear academicYear) {
        return new AcademicYearResponse(
                academicYear.getId(),
                academicYear.getCode(),
                academicYear.getStartDate(),
                academicYear.getEndDate(),
                academicYear.isCurrent(),
                academicYear.isActive(),
                academicYear.getCreatedAt(),
                academicYear.getUpdatedAt());
    }
}
