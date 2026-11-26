package com.college.erp.timetable.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A reason is mandatory: students and faculty are told why their class is not happening. */
public record LectureCancelRequest(@NotBlank @Size(max = 400) String reason) {
}
