package com.college.erp.attendance.service;

import com.college.erp.academic.domain.Section;
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.repository.LectureOverlapRow;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.security.domain.UserAccount;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The single definition of "this lecture clashes with another lecture".
 *
 * <p>Overlap is half-open: {@code existing.start < end AND existing.end > start}. A 10:00-11:00
 * class followed by an 11:00-12:00 class therefore passes, while 10:00-11:00 overlapping
 * 10:30-11:30 fails. Teacher, room and section (the student group) are checked in that order, and
 * the first collision is reported with enough detail to fix it without opening another screen.
 *
 * <p>Only {@code SCHEDULED} rows block; a cancelled lecture frees its time.
 */
@Component
public class LectureScheduleGuard {

    /** Id used as "exclude nothing"; generated ids start at 1, so this can never match. */
    private static final long NO_EXCLUSION = -1L;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final LectureSessionRepository lectureSessionRepository;

    public LectureScheduleGuard(LectureSessionRepository lectureSessionRepository) {
        this.lectureSessionRepository = lectureSessionRepository;
    }

    /**
     * Rejects the schedule if another live lecture already holds the teacher, the room or the
     * section during {@code startTime}-{@code endTime}.
     *
     * @param excludeLectureId the lecture being rescheduled, so it does not collide with itself
     */
    public void requireNoConflict(
            Section section,
            UserAccount faculty,
            String room,
            LocalDate sessionDate,
            LocalTime startTime,
            LocalTime endTime,
            Long excludeLectureId) {
        long exclude = excludeLectureId == null ? NO_EXCLUSION : excludeLectureId;

        List<LectureOverlapRow> facultyClash = lectureSessionRepository.findFacultyOverlaps(
                LectureStatus.SCHEDULED, faculty.getId(), sessionDate, startTime, endTime, exclude);
        if (!facultyClash.isEmpty()) {
            throw conflict("Faculty " + faculty.getFullName() + " already has a lecture", facultyClash.get(0));
        }

        List<LectureOverlapRow> roomClash = lectureSessionRepository.findRoomOverlaps(
                LectureStatus.SCHEDULED, room, sessionDate, startTime, endTime, exclude);
        if (!roomClash.isEmpty()) {
            throw conflict("Room " + room + " is already in use", roomClash.get(0));
        }

        List<LectureOverlapRow> sectionClash = lectureSessionRepository.findSectionOverlaps(
                LectureStatus.SCHEDULED, section.getId(), sessionDate, startTime, endTime, exclude);
        if (!sectionClash.isEmpty()) {
            throw conflict("Section " + section.getName() + " already has a lecture", sectionClash.get(0));
        }
    }

    /** One sentence naming what is blocked, which class blocks it, and when. */
    private static ConflictException conflict(String blocked, LectureOverlapRow row) {
        return new ConflictException(blocked + ": " + row.getSubjectCode() + " for section "
                + row.getSectionName() + " with " + row.getFacultyName() + " on "
                + row.getSessionDate() + " " + band(row.getStartTime(), row.getEndTime())
                + " in room " + row.getRoom() + ".");
    }

    private static String band(LocalTime start, LocalTime end) {
        return start.format(TIME) + "-" + end.format(TIME);
    }
}
