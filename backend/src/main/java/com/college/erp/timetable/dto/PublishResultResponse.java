package com.college.erp.timetable.dto;

import com.college.erp.timetable.domain.TimetableStatus;
import java.time.Instant;
import java.time.LocalDate;

/** Outcome of a publish: how many weekly classes exist and what was materialised. */
public record PublishResultResponse(
        Long id,
        TimetableStatus status,
        Instant publishedAt,
        long slotCount,
        long generatedSessions,
        long skippedSessions,
        LocalDate windowStart,
        LocalDate windowEnd) {
}
