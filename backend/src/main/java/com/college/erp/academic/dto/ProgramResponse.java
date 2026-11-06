package com.college.erp.academic.dto;

import com.college.erp.academic.domain.Program;
import java.time.Instant;

public record ProgramResponse(
        Long id,
        Long departmentId,
        String departmentCode,
        String departmentName,
        String code,
        String name,
        String degreeLevel,
        int durationYears,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static ProgramResponse from(Program program) {
        return new ProgramResponse(
                program.getId(),
                program.getDepartment().getId(),
                program.getDepartment().getCode(),
                program.getDepartment().getName(),
                program.getCode(),
                program.getName(),
                program.getDegreeLevel(),
                program.getDurationYears(),
                program.isActive(),
                program.getCreatedAt(),
                program.getUpdatedAt());
    }
}
