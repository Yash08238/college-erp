package com.college.erp.attendance.dto;

import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.domain.AttendanceStatus;
import java.time.LocalDate;
import java.time.LocalTime;

/** One recorded session in a student's history. */
public record SessionAttendanceResponse(
        Long attendanceRecordId,
        Long lectureSessionId,
        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,
        String subjectCode,
        String subjectName,
        String room,
        AttendanceStatus status) {

    public static SessionAttendanceResponse from(AttendanceRecord record) {
        return new SessionAttendanceResponse(
                record.getId(),
                record.getLectureSession().getId(),
                record.getLectureSession().getSessionDate(),
                record.getLectureSession().getStartTime(),
                record.getLectureSession().getEndTime(),
                record.getLectureSession().getSubject().getCode(),
                record.getLectureSession().getSubject().getName(),
                record.getLectureSession().getRoom(),
                record.getStatus());
    }
}
