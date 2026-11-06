package com.college.erp.academic.dto;

import jakarta.validation.constraints.NotNull;

/** Create/update payload for a faculty allocation. The account must hold the FACULTY role. */
public record FacultySubjectAssignmentRequest(
        @NotNull(message = "Faculty account is required")
        Long facultyUserId,

        @NotNull(message = "Subject is required")
        Long subjectId,

        @NotNull(message = "Academic year is required")
        Long academicYearId,

        @NotNull(message = "Section is required")
        Long sectionId,

        Boolean active) {
}
