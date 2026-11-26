package com.college.erp.timetable.dto;

import com.college.erp.timetable.domain.LectureChange;
import com.college.erp.timetable.domain.LectureChangeType;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** One entry of a lecture's change history, newest first. */
public record LectureChangeResponse(
        Long id,
        Long lectureId,
        LectureChangeType changeType,
        String reason,
        LocalDate previousDate,
        LocalTime previousStartTime,
        LocalTime previousEndTime,
        String previousRoom,
        LocalDate newDate,
        LocalTime newStartTime,
        LocalTime newEndTime,
        String newRoom,
        Long changedById,
        String changedByName,
        Instant changedAt) {

    public static LectureChangeResponse from(LectureChange change) {
        return new LectureChangeResponse(
                change.getId(),
                change.getLectureSession().getId(),
                change.getChangeType(),
                change.getReason(),
                change.getPreviousDate(),
                change.getPreviousStartTime(),
                change.getPreviousEndTime(),
                change.getPreviousRoom(),
                change.getNewDate(),
                change.getNewStartTime(),
                change.getNewEndTime(),
                change.getNewRoom(),
                change.getActor().getId(),
                change.getActor().getFullName(),
                change.getCreatedAt());
    }
}
