package com.college.erp.timetable.dto;

import java.util.List;

/**
 * A read-only weekly view for the signed-in user.
 *
 * <p>{@code audience} tells the page which header to draw: a student gets their section and only
 * sees it once it is published ({@code published=false} plus an empty week is the "not published
 * yet" state), while a faculty member gets their own classes across sections and no section header.
 */
public record MyTimetableResponse(
        String audience,
        boolean published,
        Long sectionId,
        String sectionName,
        String batchName,
        String courseName,
        String academicYearCode,
        List<TimetableSlotResponse> slots) {
}
