package com.college.erp.attendance.dto;

import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.domain.LectureStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A scheduled lecture with the labels the UI shows instead of foreign keys.
 *
 * <p>{@code timetableSlotId} is null for a lecture scheduled by hand; generated sessions point at
 * the weekly slot they came from.
 */
public record LectureResponse(
        Long id,
        Long subjectId,
        String subjectCode,
        String subjectName,
        Long sectionId,
        String sectionName,
        String batchName,
        Long facultyUserId,
        String facultyName,
        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,
        String room,
        LectureStatus status,
        String cancelledReason,
        Instant cancelledAt,
        Long timetableSlotId,
        Instant createdAt) {

    public static LectureResponse from(LectureSession lecture) {
        return new LectureResponse(
                lecture.getId(),
                lecture.getSubject().getId(),
                lecture.getSubject().getCode(),
                lecture.getSubject().getName(),
                lecture.getSection().getId(),
                lecture.getSection().getName(),
                lecture.getSection().getBatch().getName(),
                lecture.getFaculty().getId(),
                lecture.getFaculty().getFullName(),
                lecture.getSessionDate(),
                lecture.getStartTime(),
                lecture.getEndTime(),
                lecture.getRoom(),
                lecture.getStatus(),
                lecture.getCancelledReason(),
                lecture.getCancelledAt(),
                lecture.getTimetableSlotId(),
                lecture.getCreatedAt());
    }
}
