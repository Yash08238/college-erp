package com.college.erp.academic.dto;

import com.college.erp.academic.domain.SubjectPrerequisite;
import java.time.Instant;

public record SubjectPrerequisiteResponse(
        Long id,
        Long subjectId,
        String subjectCode,
        String subjectName,
        Long prerequisiteSubjectId,
        String prerequisiteSubjectCode,
        String prerequisiteSubjectName,
        Instant createdAt,
        Instant updatedAt) {

    public static SubjectPrerequisiteResponse from(SubjectPrerequisite prerequisite) {
        return new SubjectPrerequisiteResponse(
                prerequisite.getId(),
                prerequisite.getSubject().getId(),
                prerequisite.getSubject().getCode(),
                prerequisite.getSubject().getName(),
                prerequisite.getPrerequisiteSubject().getId(),
                prerequisite.getPrerequisiteSubject().getCode(),
                prerequisite.getPrerequisiteSubject().getName(),
                prerequisite.getCreatedAt(),
                prerequisite.getUpdatedAt());
    }
}
