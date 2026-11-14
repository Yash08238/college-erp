package com.college.erp.attendance.dto;

import com.college.erp.attendance.domain.AttendanceStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** A correction always carries a reason; the previous status is read from the record, not the body. */
public record AttendanceCorrectionRequest(
        @NotNull AttendanceStatus status,
        @NotBlank @Size(max = 400) String reason) {
}
