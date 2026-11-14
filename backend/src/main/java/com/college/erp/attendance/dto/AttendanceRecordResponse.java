package com.college.erp.attendance.dto;

import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.domain.AttendanceStatus;
import java.time.Instant;

/** Current state of one attendance record after a marking or a correction. */
public record AttendanceRecordResponse(
        Long id,
        Long lectureSessionId,
        Long studentId,
        String enrollmentNumber,
        String studentName,
        AttendanceStatus status,
        Long markedByUserId,
        String markedByName,
        Instant markedAt) {

    public static AttendanceRecordResponse from(AttendanceRecord record) {
        return new AttendanceRecordResponse(
                record.getId(),
                record.getLectureSession().getId(),
                record.getStudent().getId(),
                record.getStudent().getEnrollmentNumber(),
                record.getStudent().getFullName(),
                record.getStatus(),
                record.getMarkedBy().getId(),
                record.getMarkedBy().getFullName(),
                record.getMarkedAt());
    }
}
