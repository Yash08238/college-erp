package com.college.erp.timetable.dto;

import java.util.List;

/** The header plus the week it describes. */
public record TimetableDetailResponse(
        TimetableResponse timetable, List<TimetableSlotResponse> slots) {
}
