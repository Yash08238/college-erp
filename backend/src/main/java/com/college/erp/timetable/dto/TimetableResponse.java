package com.college.erp.timetable.dto;

import com.college.erp.timetable.domain.Timetable;
import com.college.erp.timetable.domain.TimetableStatus;
import java.time.Instant;

/**
 * Header row for the coordinator's list. Section, batch, course and academic year are resolved here
 * so the UI never has to join them client-side.
 */
public record TimetableResponse(
        Long id,
        Long sectionId,
        String sectionName,
        Long batchId,
        String batchName,
        String courseCode,
        String courseName,
        String academicYearCode,
        TimetableStatus status,
        Instant publishedAt,
        Long publishedById,
        String publishedByName,
        long slotCount,
        Instant createdAt) {

    public static TimetableResponse from(Timetable timetable, long slotCount) {
        return new TimetableResponse(
                timetable.getId(),
                timetable.getSection().getId(),
                timetable.getSection().getName(),
                timetable.getSection().getBatch().getId(),
                timetable.getSection().getBatch().getName(),
                timetable.getSection().getBatch().getCourse().getCode(),
                timetable.getSection().getBatch().getCourse().getName(),
                timetable.getSection().getBatch().getAcademicYear().getCode(),
                timetable.getStatus(),
                timetable.getPublishedAt(),
                timetable.getPublishedBy() == null ? null : timetable.getPublishedBy().getId(),
                timetable.getPublishedBy() == null ? null : timetable.getPublishedBy().getFullName(),
                slotCount,
                timetable.getCreatedAt());
    }
}
