package com.college.erp.timetable.service;

import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.dto.LectureResponse;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.attendance.service.LectureScheduleGuard;
import com.college.erp.attendance.service.LectureService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.locking.TimetableWriteLock;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.timetable.domain.LectureChange;
import com.college.erp.timetable.domain.LectureChangeType;
import com.college.erp.timetable.dto.LectureChangeResponse;
import com.college.erp.timetable.dto.LectureRescheduleRequest;
import com.college.erp.timetable.repository.LectureChangeRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancelling and moving a single lecture.
 *
 * <p>Both operations are refused once attendance is marked: that sheet is the evidence the class
 * happened, and cancelling afterwards would silently change the attendance percentage of every
 * student in the section. A reschedule re-runs the same overlap rule as scheduling, because a new
 * time can collide even when the original did not.
 *
 * <p>Each change writes a {@code lecture_changes} row (reason plus the previous values), an audit
 * entry, and a notification to the teacher and the section.
 */
@Service
public class LectureChangeService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final LectureSessionRepository lectureSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final LectureChangeRepository lectureChangeRepository;
    private final LectureScheduleGuard scheduleGuard;
    private final LectureService lectureService;
    private final ScheduleNotifier notifier;
    private final TimetableWriteLock writeLock;
    private final AuditRecorder auditRecorder;
    private final UserAccountRepository userAccountRepository;

    public LectureChangeService(
            LectureSessionRepository lectureSessionRepository,
            AttendanceRecordRepository attendanceRecordRepository,
            LectureChangeRepository lectureChangeRepository,
            LectureScheduleGuard scheduleGuard,
            LectureService lectureService,
            ScheduleNotifier notifier,
            TimetableWriteLock writeLock,
            AuditRecorder auditRecorder,
            UserAccountRepository userAccountRepository) {
        this.lectureSessionRepository = lectureSessionRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.lectureChangeRepository = lectureChangeRepository;
        this.scheduleGuard = scheduleGuard;
        this.lectureService = lectureService;
        this.notifier = notifier;
        this.writeLock = writeLock;
        this.auditRecorder = auditRecorder;
        this.userAccountRepository = userAccountRepository;
    }

    @Transactional
    public LectureResponse cancel(Long lectureId, String reason, Long actorId) {
        writeLock.acquire();
        LectureSession lecture = requireLocked(lectureId);
        if (lecture.getStatus() == LectureStatus.CANCELLED) {
            throw new ConflictException("This lecture is already cancelled.");
        }
        if (attendanceRecordRepository.countByLectureSessionId(lectureId) > 0) {
            throw new BusinessRuleException("Attendance for this lecture is already marked, so the"
                    + " class has been held and cannot be cancelled.");
        }
        String trimmed = requireReason(reason, "cancellation");

        lecture.setStatus(LectureStatus.CANCELLED);
        lecture.setCancelledReason(trimmed);
        lecture.setCancelledAt(Instant.now());
        lectureSessionRepository.save(lecture);

        LectureChange change = new LectureChange();
        change.setLectureSession(lecture);
        change.setChangeType(LectureChangeType.CANCELLED);
        change.setReason(trimmed);
        change.setPreviousDate(lecture.getSessionDate());
        change.setPreviousStartTime(lecture.getStartTime());
        change.setPreviousEndTime(lecture.getEndTime());
        change.setPreviousRoom(lecture.getRoom());
        change.setActor(actor(actorId));
        lectureChangeRepository.save(change);

        String details = "subject=" + lecture.getSubject().getCode()
                + " section=" + lecture.getSection().getName()
                + " on " + lecture.getSessionDate() + " " + band(lecture.getStartTime(), lecture.getEndTime())
                + " reason=" + trimmed;
        auditRecorder.record(actorId, "LECTURE_CANCELLED", "LECTURE_SESSION", lectureId, details);
        notifier.notify(lecture.getFaculty(), "Lecture cancelled", describe(lecture)
                + " has been cancelled: " + trimmed);
        notifier.notifySectionStudents(lecture.getSection(), "Lecture cancelled",
                describe(lecture) + " has been cancelled: " + trimmed);

        return LectureResponse.from(lecture);
    }

    @Transactional
    public LectureResponse reschedule(Long lectureId, LectureRescheduleRequest request, Long actorId) {
        writeLock.acquire();
        LectureSession lecture = requireLocked(lectureId);
        if (lecture.getStatus() == LectureStatus.CANCELLED) {
            throw new ConflictException("A cancelled lecture cannot be rescheduled;"
                    + " schedule a new lecture instead.");
        }
        if (attendanceRecordRepository.countByLectureSessionId(lectureId) > 0) {
            throw new BusinessRuleException("Attendance for this lecture is already marked, so it"
                    + " cannot be moved. Use an attendance correction instead.");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            throw new InvalidRequestException("The end time must be after the start time.");
        }
        String room = request.room().trim();
        if (room.isEmpty()) {
            throw new InvalidRequestException("A room is required.");
        }
        String reason = requireReason(request.reason(), "reschedule");

        scheduleGuard.requireNoConflict(lecture.getSection(), lecture.getFaculty(), room,
                request.sessionDate(), request.startTime(), request.endTime(), lecture.getId());

        String label = describe(lecture);
        LocalDate previousDate = lecture.getSessionDate();
        LocalTime previousStart = lecture.getStartTime();
        LocalTime previousEnd = lecture.getEndTime();
        String previousRoom = lecture.getRoom();

        lecture.setSessionDate(request.sessionDate());
        lecture.setStartTime(request.startTime());
        lecture.setEndTime(request.endTime());
        lecture.setRoom(room);
        lectureSessionRepository.save(lecture);

        LectureChange change = new LectureChange();
        change.setLectureSession(lecture);
        change.setChangeType(LectureChangeType.RESCHEDULED);
        change.setReason(reason);
        change.setPreviousDate(previousDate);
        change.setPreviousStartTime(previousStart);
        change.setPreviousEndTime(previousEnd);
        change.setPreviousRoom(previousRoom);
        change.setNewDate(request.sessionDate());
        change.setNewStartTime(request.startTime());
        change.setNewEndTime(request.endTime());
        change.setNewRoom(room);
        change.setActor(actor(actorId));
        lectureChangeRepository.save(change);

        String details = "subject=" + lecture.getSubject().getCode()
                + " section=" + lecture.getSection().getName()
                + " from=" + previousDate + " " + band(previousStart, previousEnd) + " " + previousRoom
                + " to=" + request.sessionDate() + " " + band(request.startTime(), request.endTime())
                + " " + room + " reason=" + reason;
        auditRecorder.record(actorId, "LECTURE_RESCHEDULED", "LECTURE_SESSION", lectureId, details);

        String message = label + " has been moved from " + previousDate + " "
                + band(previousStart, previousEnd) + " (" + previousRoom + ") to "
                + request.sessionDate() + " " + band(request.startTime(), request.endTime())
                + " (room " + room + "): " + reason;
        notifier.notify(lecture.getFaculty(), "Lecture rescheduled", message);
        notifier.notifySectionStudents(lecture.getSection(), "Lecture rescheduled", message);

        return LectureResponse.from(lecture);
    }

    /** Change history, readable by exactly the people who may read the lecture itself. */
    @Transactional(readOnly = true)
    public List<LectureChangeResponse> history(Long lectureId, AppUserDetails principal) {
        lectureService.get(lectureId, principal);
        return lectureChangeRepository.findByLectureSessionIdOrderByCreatedAtDesc(lectureId).stream()
                .map(LectureChangeResponse::from)
                .toList();
    }

    private LectureSession requireLocked(Long lectureId) {
        return lectureSessionRepository.findByIdForUpdate(lectureId)
                .orElseThrow(() -> new ResourceNotFoundException("Lecture session", lectureId));
    }

    private UserAccount actor(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException(
                        "Actor " + actorId + " not found for a lecture change"));
    }

    private static String requireReason(String reason, String operation) {
        String trimmed = reason == null ? "" : reason.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidRequestException("A reason is required for a " + operation + ".");
        }
        return trimmed;
    }

    private static String describe(LectureSession lecture) {
        return lecture.getSubject().getCode() + " for section " + lecture.getSection().getName()
                + " on " + lecture.getSessionDate() + " "
                + band(lecture.getStartTime(), lecture.getEndTime());
    }

    private static String band(LocalTime start, LocalTime end) {
        return start.format(TIME) + "-" + end.format(TIME);
    }
}
