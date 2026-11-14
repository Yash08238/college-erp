package com.college.erp.attendance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Schedule for one lecture. The faculty member must already be allocated to the subject, section
 * and academic year, so creation cannot invent a teaching assignment.
 */
public record LectureRequest(
        @NotNull Long subjectId,
        @NotNull Long sectionId,
        @NotNull Long facultyUserId,
        @NotNull LocalDate sessionDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotBlank @Size(max = 60) String room) {
}
