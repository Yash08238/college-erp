package com.college.erp.attendance.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Overall and subject-wise attendance of one student.
 *
 * <p>{@code belowThreshold} is false when there are no recorded sessions: no data is not the same
 * as an absence, so a fresh student is never flagged.
 */
public record AttendanceSummaryResponse(
        Long studentId,
        String enrollmentNumber,
        String fullName,
        BigDecimal thresholdPercent,
        long totalSessions,
        long attendedSessions,
        BigDecimal percentage,
        boolean belowThreshold,
        List<SubjectAttendanceResponse> subjects) {
}
