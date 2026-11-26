package com.college.erp.timetable.dto;

import com.college.erp.timetable.domain.TimetableSlot;
import java.time.LocalTime;

/** A weekly class with the labels and the day name the grid renders. */
public record TimetableSlotResponse(
        Long id,
        Long sectionId,
        String sectionName,
        Long subjectId,
        String subjectCode,
        String subjectName,
        Long facultyUserId,
        String facultyName,
        int dayOfWeek,
        String dayName,
        LocalTime startTime,
        LocalTime endTime,
        String room) {

    private static final String[] DAY_NAMES = {
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    /** ISO day number to display name; also used by the conflict messages. */
    public static String dayName(int dayOfWeek) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new IllegalArgumentException("Day of week must be 1-7, got " + dayOfWeek);
        }
        return DAY_NAMES[dayOfWeek - 1];
    }

    public static TimetableSlotResponse from(TimetableSlot slot) {
        return new TimetableSlotResponse(
                slot.getId(),
                slot.getTimetable().getSection().getId(),
                slot.getTimetable().getSection().getName(),
                slot.getSubject().getId(),
                slot.getSubject().getCode(),
                slot.getSubject().getName(),
                slot.getFaculty().getId(),
                slot.getFaculty().getFullName(),
                slot.getDayOfWeek(),
                dayName(slot.getDayOfWeek()),
                slot.getStartTime(),
                slot.getEndTime(),
                slot.getRoom());
    }
}
