package com.college.erp.attendance.service;

import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.domain.AttendanceCorrection;
import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.domain.AttendanceStatus;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.dto.AttendanceCorrectionRequest;
import com.college.erp.attendance.dto.AttendanceRecordResponse;
import com.college.erp.attendance.dto.LectureAttendanceResponse;
import com.college.erp.attendance.dto.LectureResponse;
import com.college.erp.attendance.dto.MarkAttendanceRequest;
import com.college.erp.attendance.dto.MarkItemRequest;
import com.college.erp.attendance.dto.RosterEntryResponse;
import com.college.erp.attendance.repository.AttendanceCorrectionRepository;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marking and correcting attendance.
 *
 * <p>Marking is a one-shot, whole-roster operation: the payload must cover every actively enrolled
 * student exactly once, and a second marking of the same lecture is refused. Anything that changes
 * afterwards goes through {@link #correct}, which stores the previous status, requires a reason and
 * writes an audit row, so history is never rewritten.
 */
@Service
public class AttendanceService {

    private static final int MAX_REASON_LENGTH = 400;

    private final LectureService lectureService;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final AttendanceCorrectionRepository attendanceCorrectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditRecorder auditRecorder;
    private final LowAttendanceNotifier lowAttendanceNotifier;

    public AttendanceService(
            LectureService lectureService,
            AttendanceRecordRepository attendanceRecordRepository,
            AttendanceCorrectionRepository attendanceCorrectionRepository,
            EnrollmentRepository enrollmentRepository,
            UserAccountRepository userAccountRepository,
            AuditRecorder auditRecorder,
            LowAttendanceNotifier lowAttendanceNotifier) {
        this.lectureService = lectureService;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.attendanceCorrectionRepository = attendanceCorrectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userAccountRepository = userAccountRepository;
        this.auditRecorder = auditRecorder;
        this.lowAttendanceNotifier = lowAttendanceNotifier;
    }

    @Transactional(readOnly = true)
    public LectureAttendanceResponse roster(Long lectureId, AppUserDetails principal) {
        LectureSession lecture = lectureService.require(lectureId);
        authoriseRosterRead(lecture, principal);
        return buildRoster(lecture);
    }

    @Transactional
    public LectureAttendanceResponse mark(
            Long lectureId, MarkAttendanceRequest request, AppUserDetails principal) {
        LectureSession lecture = lectureService.require(lectureId);
        requireAssignedFaculty(lecture, principal);
        // Serialise concurrent markings before the "already marked" check, otherwise both
        // requests read zero rows and the loser fails on the unique constraint instead.
        lectureService.lockForMarking(lecture);

        // A cancelled class did not happen; a roster for it would corrupt every percentage.
        if (lecture.getStatus() == LectureStatus.CANCELLED) {
            throw new ConflictException("This lecture was cancelled ("
                    + lecture.getCancelledReason() + "), so its attendance cannot be marked.");
        }

        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionAndStatus(
                lecture.getSection().getId(), EnrollmentStatus.ACTIVE);
        if (enrollments.isEmpty()) {
            throw new BusinessRuleException("Section " + lecture.getSection().getName()
                    + " has no active students, so there is nothing to mark.");
        }
        if (attendanceRecordRepository.countByLectureSessionId(lectureId) > 0) {
            throw new ConflictException(
                    "Attendance for this lecture is already marked. Use a correction to change a status.");
        }

        Map<Long, Enrollment> roster = enrollments.stream().collect(Collectors.toMap(
                enrollment -> enrollment.getStudent().getId(),
                Function.identity(),
                (first, second) -> first,
                LinkedHashMap::new));
        Map<Long, AttendanceStatus> requested = new LinkedHashMap<>();
        for (MarkItemRequest item : request.records()) {
            AttendanceStatus previous = requested.putIfAbsent(item.studentId(), item.status());
            if (previous != null) {
                throw new InvalidRequestException(
                        "Student " + item.studentId() + " appears more than once in the marking.");
            }
        }
        List<Long> unknown = requested.keySet().stream()
                .filter(studentId -> !roster.containsKey(studentId))
                .toList();
        if (!unknown.isEmpty()) {
            throw new InvalidRequestException("These students are not actively enrolled in section "
                    + lecture.getSection().getName() + ": " + joinIds(unknown));
        }
        List<String> missing = enrollments.stream()
                .map(Enrollment::getStudent)
                .filter(student -> !requested.containsKey(student.getId()))
                .map(Student::getEnrollmentNumber)
                .toList();
        if (!missing.isEmpty()) {
            throw new InvalidRequestException("Attendance is missing for " + missing.size()
                    + " active student(s) of section " + lecture.getSection().getName() + ": "
                    + String.join(", ", missing));
        }

        UserAccount marker = requireActor(principal.getId());
        Instant now = Instant.now();
        List<AttendanceRecord> records = enrollments.stream().map(enrollment -> {
            AttendanceRecord record = new AttendanceRecord();
            record.setLectureSession(lecture);
            record.setStudent(enrollment.getStudent());
            record.setStatus(requested.get(enrollment.getStudent().getId()));
            record.setMarkedBy(marker);
            record.setMarkedAt(now);
            return record;
        }).toList();
        attendanceRecordRepository.saveAll(records);

        auditRecorder.record(
                principal.getId(),
                "ATTENDANCE_MARKED",
                "LECTURE_SESSION",
                lecture.getId(),
                "Marked " + records.size() + " students: " + countByStatus(records) + ".");
        lowAttendanceNotifier.refresh(enrollments.stream()
                .map(enrollment -> enrollment.getStudent().getId())
                .toList());
        return buildRoster(lecture);
    }

    @Transactional
    public AttendanceRecordResponse correct(
            Long recordId, AttendanceCorrectionRequest request, AppUserDetails principal) {
        // Row lock: two corrections of the same record must not both start from the same
        // previous status, or the history would claim a transition that never happened.
        AttendanceRecord record = attendanceRecordRepository.findByIdForUpdate(recordId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendance record", recordId));
        requireAssignedFaculty(record.getLectureSession(), principal);

        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.isEmpty()) {
            throw new InvalidRequestException("A correction requires a reason.");
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            throw new InvalidRequestException(
                    "The reason must be at most " + MAX_REASON_LENGTH + " characters.");
        }
        AttendanceStatus previousStatus = record.getStatus();
        if (previousStatus == request.status()) {
            throw new InvalidRequestException(
                    "The new status is the same as the current status; no correction was recorded.");
        }

        UserAccount actor = requireActor(principal.getId());
        Instant now = Instant.now();
        AttendanceCorrection correction = new AttendanceCorrection();
        correction.setAttendanceRecord(record);
        correction.setPreviousStatus(previousStatus);
        correction.setNewStatus(request.status());
        correction.setReason(reason);
        correction.setCorrectedBy(actor);
        correction.setCorrectedAt(now);
        attendanceCorrectionRepository.save(correction);

        // The record carries the current state and the last actor; the correction row carries history.
        record.setStatus(request.status());
        record.setMarkedBy(actor);
        record.setMarkedAt(now);
        attendanceRecordRepository.save(record);

        auditRecorder.record(
                principal.getId(),
                "ATTENDANCE_CORRECTED",
                "ATTENDANCE_RECORD",
                record.getId(),
                "Status " + previousStatus + " -> " + request.status() + " for student "
                        + record.getStudent().getEnrollmentNumber() + " in lecture "
                        + record.getLectureSession().getId() + ". Reason: " + reason);
        lowAttendanceNotifier.refresh(List.of(record.getStudent().getId()));
        return AttendanceRecordResponse.from(record);
    }

    private LectureAttendanceResponse buildRoster(LectureSession lecture) {
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionAndStatus(
                lecture.getSection().getId(), EnrollmentStatus.ACTIVE);
        Map<Long, AttendanceRecord> recordsByStudent =
                attendanceRecordRepository.findByLectureSessionId(lecture.getId()).stream()
                        .collect(Collectors.toMap(
                                record -> record.getStudent().getId(),
                                Function.identity()));
        List<RosterEntryResponse> entries = enrollments.stream()
                .map(enrollment -> {
                    Student student = enrollment.getStudent();
                    AttendanceRecord record = recordsByStudent.get(student.getId());
                    return new RosterEntryResponse(
                            student.getId(),
                            student.getEnrollmentNumber(),
                            student.getFullName(),
                            record == null ? null : record.getStatus(),
                            record == null ? null : record.getId());
                })
                .toList();
        return new LectureAttendanceResponse(
                LectureResponse.from(lecture), !recordsByStudent.isEmpty(), entries);
    }

    private void authoriseRosterRead(LectureSession lecture, AppUserDetails principal) {
        if (LectureService.isOversight(principal)) {
            return;
        }
        if (LectureService.isFaculty(principal)
                && lecture.getFaculty().getId().equals(principal.getId())) {
            return;
        }
        throw new ForbiddenOperationException(
                "Only the assigned faculty member can see this lecture's roster.");
    }

    private void requireAssignedFaculty(LectureSession lecture, AppUserDetails principal) {
        if (!LectureService.isFaculty(principal)
                || !lecture.getFaculty().getId().equals(principal.getId())) {
            throw new ForbiddenOperationException(
                    "Only the faculty member assigned to this lecture may mark or correct attendance.");
        }
    }

    private UserAccount requireActor(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated account " + actorId + " no longer exists."));
    }

    private static String countByStatus(List<AttendanceRecord> records) {
        Map<AttendanceStatus, Long> counts = records.stream().collect(Collectors.groupingBy(
                AttendanceRecord::getStatus, Collectors.counting()));
        return Arrays.stream(AttendanceStatus.values())
                .map(status -> status.name().toLowerCase(Locale.ROOT) + "="
                        + counts.getOrDefault(status, 0L))
                .collect(Collectors.joining(", "));
    }

    private static String joinIds(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
