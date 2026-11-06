package com.college.erp.academic.dto;

import jakarta.validation.constraints.NotNull;

/** Create payload for a prerequisite link. The two subjects must differ. */
public record SubjectPrerequisiteRequest(
        @NotNull(message = "Subject is required")
        Long subjectId,

        @NotNull(message = "Prerequisite subject is required")
        Long prerequisiteSubjectId) {
}
