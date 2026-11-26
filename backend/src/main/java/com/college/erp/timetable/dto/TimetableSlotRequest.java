package com.college.erp.timetable.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;

/**
 * One recurring class. The teacher must already be allocated to the subject and section, so a slot
 * cannot invent a teaching assignment. {@code dayOfWeek} is the ISO-8601 day number (1 = Monday,
 * 7 = Sunday).
 */
public record TimetableSlotRequest(
        @NotNull Long subjectId,
        @NotNull Long facultyUserId,
        @NotNull @Min(1) @Max(7) Integer dayOfWeek,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotBlank @Size(max = 60) String room) {
}
