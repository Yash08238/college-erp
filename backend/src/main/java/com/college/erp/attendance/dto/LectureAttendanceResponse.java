package com.college.erp.attendance.dto;

import java.util.List;

/** The lecture, its marking state and one row per actively enrolled student. */
public record LectureAttendanceResponse(
        LectureResponse lecture,
        boolean marked,
        List<RosterEntryResponse> entries) {
}
