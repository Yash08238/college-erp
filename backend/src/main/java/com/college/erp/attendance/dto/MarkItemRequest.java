package com.college.erp.attendance.dto;

import com.college.erp.attendance.domain.AttendanceStatus;
import jakarta.validation.constraints.NotNull;

/** One student's outcome inside a bulk marking request. */
public record MarkItemRequest(
        @NotNull Long studentId,
        @NotNull AttendanceStatus status) {
}
