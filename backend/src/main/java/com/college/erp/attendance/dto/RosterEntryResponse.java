package com.college.erp.attendance.dto;

import com.college.erp.attendance.domain.AttendanceStatus;

/**
 * One student on the marking roster.
 *
 * <p>{@code status} and {@code recordId} are null before the lecture is marked; after that the
 * record id is what a correction targets.
 */
public record RosterEntryResponse(
        Long studentId,
        String enrollmentNumber,
        String fullName,
        AttendanceStatus status,
        Long recordId) {
}
