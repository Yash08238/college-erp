package com.college.erp.timetable.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/** Move one lecture to a new date, time or room; the reason is mandatory. */
public record LectureRescheduleRequest(
        @NotNull LocalDate sessionDate,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotBlank @Size(max = 60) String room,
        @NotBlank @Size(max = 400) String reason) {
}
