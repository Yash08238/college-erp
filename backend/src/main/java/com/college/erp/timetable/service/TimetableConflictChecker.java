package com.college.erp.timetable.service;

import com.college.erp.academic.domain.Section;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.timetable.repository.SlotOverlapRow;
import com.college.erp.timetable.repository.TimetableSlotRepository;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Weekly-slot conflicts: teacher, room and student group across every section's timetable.
 *
 * <p>Draft timetables are included on purpose. A room and a teacher are held while planning too, so
 * filtering on "published" would let two coordinators double-book a lab and only discover it when
 * both weeks go live.
 *
 * <p>Same half-open overlap rule as {@link com.college.erp.attendance.service.LectureScheduleGuard}:
 * back-to-back classes are legal, one shared minute is not.
 */
@Component
public class TimetableConflictChecker {

    private static final long NO_EXCLUSION = -1L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DAY_NAMES = {
            "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    private final TimetableSlotRepository timetableSlotRepository;

    public TimetableConflictChecker(TimetableSlotRepository timetableSlotRepository) {
        this.timetableSlotRepository = timetableSlotRepository;
    }

    public void requireNoConflict(
            Section section,
            UserAccount faculty,
            String room,
            int dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            Long excludeSlotId) {
        long exclude = excludeSlotId == null ? NO_EXCLUSION : excludeSlotId;
        String day = dayName(dayOfWeek);

        List<SlotOverlapRow> facultyClash = timetableSlotRepository.findFacultyOverlaps(
                faculty.getId(), dayOfWeek, startTime, endTime, exclude);
        if (!facultyClash.isEmpty()) {
            throw new ConflictException("Faculty " + faculty.getFullName() + " already teaches "
                    + describe(facultyClash.get(0), day) + ".");
        }

        List<SlotOverlapRow> roomClash = timetableSlotRepository.findRoomOverlaps(
                room, dayOfWeek, startTime, endTime, exclude);
        if (!roomClash.isEmpty()) {
            throw new ConflictException("Room " + room + " is already used by "
                    + describe(roomClash.get(0), day) + ".");
        }

        List<SlotOverlapRow> sectionClash = timetableSlotRepository.findSectionOverlaps(
                section.getId(), dayOfWeek, startTime, endTime, exclude);
        if (!sectionClash.isEmpty()) {
            throw new ConflictException("Section " + section.getName() + " already has "
                    + describe(sectionClash.get(0), day) + ".");
        }
    }

    /** {@code CS101 with section A (Faculty X), Monday 10:00-11:00 in room 12} */
    private static String describe(SlotOverlapRow row, String day) {
        return row.getSubjectCode() + " with section " + row.getSectionName() + " ("
                + row.getFacultyName() + "), " + day + " " + band(row.getStartTime(), row.getEndTime())
                + " in room " + row.getRoom();
    }

    static String dayName(int dayOfWeek) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            throw new IllegalArgumentException("Day of week must be 1-7, got " + dayOfWeek);
        }
        return DAY_NAMES[dayOfWeek - 1];
    }

    private static String band(LocalTime start, LocalTime end) {
        return start.format(TIME) + "-" + end.format(TIME);
    }
}
