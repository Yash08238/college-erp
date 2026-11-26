package com.college.erp.timetable.service;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Section;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.attendance.repository.LectureWindowRow;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.locking.TimetableWriteLock;
import com.college.erp.config.TimetableProperties;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.timetable.domain.Timetable;
import com.college.erp.timetable.domain.TimetableSlot;
import com.college.erp.timetable.domain.TimetableStatus;
import com.college.erp.timetable.dto.PublishResultResponse;
import com.college.erp.timetable.repository.TimetableRepository;
import com.college.erp.timetable.repository.TimetableSlotRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Publishing: turn a weekly pattern into real lecture sessions.
 *
 * <p>All of it is one transaction. The header is locked first (so a second publish sees PUBLISHED
 * and stops), the sessions are written, the header is flipped, the affected people are notified and
 * the result is audited together. Any failure leaves the timetable in DRAFT with no lectures.
 *
 * <p>Generation is bounded and idempotent: {@code app.timetable.generate-weeks} dates from today (or
 * the academic-year start, whichever is later), clipped to the academic-year end, and a date is
 * skipped when the slot already has a session or when a live lecture already holds the section,
 * the teacher or the room at that moment.
 */
@Service
public class TimetablePublishService {

    private final TimetableRepository timetableRepository;
    private final TimetableSlotRepository timetableSlotRepository;
    private final LectureSessionRepository lectureSessionRepository;
    private final UserAccountRepository userAccountRepository;
    private final TimetableWriteLock writeLock;
    private final ScheduleNotifier notifier;
    private final AuditRecorder auditRecorder;
    private final TimetableProperties properties;
    private final Clock clock;

    public TimetablePublishService(
            TimetableRepository timetableRepository,
            TimetableSlotRepository timetableSlotRepository,
            LectureSessionRepository lectureSessionRepository,
            UserAccountRepository userAccountRepository,
            TimetableWriteLock writeLock,
            ScheduleNotifier notifier,
            AuditRecorder auditRecorder,
            TimetableProperties properties,
            Clock clock) {
        this.timetableRepository = timetableRepository;
        this.timetableSlotRepository = timetableSlotRepository;
        this.lectureSessionRepository = lectureSessionRepository;
        this.userAccountRepository = userAccountRepository;
        this.writeLock = writeLock;
        this.notifier = notifier;
        this.auditRecorder = auditRecorder;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public PublishResultResponse publish(Long timetableId, Long actorId) {
        writeLock.acquire();
        Timetable timetable = timetableRepository.findByIdForUpdate(timetableId)
                .orElseThrow(() -> new ResourceNotFoundException("Timetable", timetableId));
        if (timetable.getStatus() == TimetableStatus.PUBLISHED) {
            throw new ConflictException("The timetable of section "
                    + timetable.getSection().getName() + " is already published.");
        }

        Section section = timetable.getSection();
        List<TimetableSlot> slots =
                timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(timetableId);
        if (slots.isEmpty()) {
            throw new BusinessRuleException("Section " + section.getName()
                    + " has no timetable slots yet, so there is nothing to publish.");
        }

        AcademicYear year = section.getBatch().getAcademicYear();
        LocalDate today = LocalDate.now(clock);
        LocalDate windowStart = today.isAfter(year.getStartDate()) ? today : year.getStartDate();
        LocalDate horizon = today.plusWeeks(properties.generateWeeks());
        LocalDate windowEnd = horizon.isAfter(year.getEndDate()) ? year.getEndDate() : horizon;

        Generation generation = generate(section, slots, windowStart, windowEnd);

        UserAccount publisher = userAccountRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException(
                        "Publisher " + actorId + " not found for timetable " + timetableId));
        timetable.setStatus(TimetableStatus.PUBLISHED);
        timetable.setPublishedAt(Instant.now(clock));
        timetable.setPublishedBy(publisher);
        timetableRepository.save(timetable);

        int notifiedStudents = notifier.notifySectionStudents(section, "Timetable published",
                "The timetable for section '" + section.getName() + "' of '"
                        + section.getBatch().getCourse().getName() + "' is published: "
                        + slots.size() + " weekly class(es) from " + windowStart + " to "
                        + windowEnd + ".");
        Map<Long, Integer> classesByFaculty = new LinkedHashMap<>();
        Map<Long, UserAccount> facultyById = new LinkedHashMap<>();
        for (TimetableSlot slot : slots) {
            facultyById.putIfAbsent(slot.getFaculty().getId(), slot.getFaculty());
            classesByFaculty.merge(slot.getFaculty().getId(), 1, Integer::sum);
        }
        for (Map.Entry<Long, UserAccount> entry : facultyById.entrySet()) {
            notifier.notify(entry.getValue(), "Teaching schedule published",
                    "Your teaching schedule for section '" + section.getName() + "' of '"
                            + section.getBatch().getCourse().getName() + "' is published: "
                            + classesByFaculty.get(entry.getKey()) + " weekly class(es).");
        }

        auditRecorder.record(actorId, "TIMETABLE_PUBLISHED", "TIMETABLE", timetable.getId(),
                "section=" + section.getName()
                        + " slots=" + slots.size()
                        + " generated=" + generation.generated()
                        + " skipped=" + generation.skipped()
                        + " window=" + windowStart + ".." + windowEnd
                        + " studentsNotified=" + notifiedStudents
                        + " facultyNotified=" + facultyById.size());

        return new PublishResultResponse(
                timetable.getId(),
                timetable.getStatus(),
                timetable.getPublishedAt(),
                slots.size(),
                generation.generated(),
                generation.skipped(),
                windowStart,
                windowEnd);
    }

    /** Writes one session per slot per matching weekday, skipping dates that are already taken. */
    private Generation generate(
            Section section, List<TimetableSlot> slots, LocalDate windowStart, LocalDate windowEnd) {
        if (windowStart.isAfter(windowEnd)) {
            return new Generation(0, 0);
        }

        List<Long> facultyIds = slots.stream().map(slot -> slot.getFaculty().getId()).distinct().toList();
        List<String> rooms = slots.stream().map(TimetableSlot::getRoom).distinct().toList();
        List<LectureWindowRow> occupied = new ArrayList<>(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, windowStart, windowEnd, section.getId(), facultyIds, rooms));

        List<LectureSession> created = new ArrayList<>();
        long skipped = 0;
        for (TimetableSlot slot : slots) {
            for (LocalDate date = windowStart; !date.isAfter(windowEnd); date = date.plusDays(1)) {
                if (date.getDayOfWeek().getValue() != slot.getDayOfWeek()) {
                    continue;
                }
                if (isTaken(occupied, slot, date, section.getId())) {
                    skipped++;
                    continue;
                }
                LectureSession session = new LectureSession();
                session.setSubject(slot.getSubject());
                session.setSection(section);
                session.setFaculty(slot.getFaculty());
                session.setSessionDate(date);
                session.setStartTime(slot.getStartTime());
                session.setEndTime(slot.getEndTime());
                session.setRoom(slot.getRoom());
                session.setTimetableSlotId(slot.getId());
                created.add(session);
                // Tracked so two slots published together cannot double-book the same instant.
                occupied.add(new WindowRow(null, date, slot.getStartTime(), slot.getEndTime(),
                        slot.getRoom(), slot.getFaculty().getId(), section.getId()));
            }
        }
        if (!created.isEmpty()) {
            lectureSessionRepository.saveAll(created);
        }
        return new Generation(created.size(), skipped);
    }

    private static boolean isTaken(
            List<LectureWindowRow> occupied, TimetableSlot slot, LocalDate date, Long sectionId) {
        for (LectureWindowRow row : occupied) {
            if (!date.equals(row.getSessionDate())) {
                continue;
            }
            boolean overlaps = row.getStartTime().isBefore(slot.getEndTime())
                    && row.getEndTime().isAfter(slot.getStartTime());
            if (!overlaps) {
                continue;
            }
            if (row.getSectionId().equals(sectionId)
                    || row.getFacultyId().equals(slot.getFaculty().getId())
                    || row.getRoom().equals(slot.getRoom())) {
                return true;
            }
        }
        return false;
    }

    /** Counts reported by a publish and written into the audit entry. */
    private record Generation(long generated, long skipped) {
    }

    /** In-memory twin of {@link LectureWindowRow} for sessions created by this publish. */
    private record WindowRow(
            Long id,
            LocalDate sessionDate,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            Long facultyId,
            Long sectionId) implements LectureWindowRow {

        @Override
        public Long getId() {
            return id;
        }

        @Override
        public LocalDate getSessionDate() {
            return sessionDate;
        }

        @Override
        public LocalTime getStartTime() {
            return startTime;
        }

        @Override
        public LocalTime getEndTime() {
            return endTime;
        }

        @Override
        public String getRoom() {
            return room;
        }

        @Override
        public Long getFacultyId() {
            return facultyId;
        }

        @Override
        public Long getSectionId() {
            return sectionId;
        }
    }
}
