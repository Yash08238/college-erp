package com.college.erp.attendance.dto;

import java.math.BigDecimal;

/** Attendance of one subject, with the threshold verdict computed by the server. */
public record SubjectAttendanceResponse(
        Long subjectId,
        String subjectCode,
        String subjectName,
        long total,
        long attended,
        BigDecimal percentage,
        boolean belowThreshold) {
}
