package com.college.erp.timetable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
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
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.locking.TimetableWriteLock;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.timetable.domain.LectureChange;
import com.college.erp.timetable.domain.LectureChangeType;
import com.college.erp.timetable.dto.LectureChangeResponse;
import com.college.erp.timetable.dto.LectureRescheduleRequest;
import com.college.erp.timetable.repository.LectureChangeRepository;
import com.college.erp.timetable.service.LectureChangeService;
import com.college.erp.timetable.service.ScheduleNotifier;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Cancelling and rescheduling a single lecture: the history row, the audit entry, the notification,
 * and the refusals that keep attendance honest.
 */
@ExtendWith(MockitoExtension.class)
class LectureChangeServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 9);
    private static final LocalTime START = LocalTime.of(10, 0);
    private static final LocalTime END = LocalTime.of(11, 0);
    private static final String ROOM = "Room 12";

    @Mock
    private LectureSessionRepository lectureSessionRepository;

    @Mock
    private AttendanceRecordRepository attendanceRecordRepository;

    @Mock
    private LectureChangeRepository lectureChangeRepository;

    @Mock
    private LectureScheduleGuard scheduleGuard;

    @Mock
    private LectureService lectureService;

    @Mock
    private ScheduleNotifier notifier;

    @Mock
    private TimetableWriteLock writeLock;

    @Mock
    private AuditRecorder auditRecorder;

    @Mock
    private UserAccountRepository userAccountRepository;

    private LectureChangeService changeService;

    @BeforeEach
    void setUp() {
        changeService = new LectureChangeService(
                lectureSessionRepository,
                attendanceRecordRepository,
                lectureChangeRepository,
                scheduleGuard,
                lectureService,
                notifier,
                writeLock,
                auditRecorder,
                userAccountRepository);
    }

    @Test
    void cancelMarksTheLectureWritesHistoryAuditsAndNotifies() {
        LectureSession lecture = lecture();
        when(lectureSessionRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lecture));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(0L);
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));

        LectureResponse response = changeService.cancel(50L, "  Faculty on leave  ", 1L);

        assertThat(response.status()).isEqualTo(LectureStatus.CANCELLED);
        assertThat(response.cancelledReason()).isEqualTo("Faculty on leave");
        assertThat(lecture.getCancelledAt()).isNotNull();
        verify(writeLock).acquire();

        ArgumentCaptor<LectureChange> change = ArgumentCaptor.captor();
        verify(lectureChangeRepository).save(change.capture());
        assertThat(change.getValue().getChangeType()).isEqualTo(LectureChangeType.CANCELLED);
        assertThat(change.getValue().getReason()).isEqualTo("Faculty on leave");
        assertThat(change.getValue().getPreviousDate()).isEqualTo(DATE);
        assertThat(change.getValue().getPreviousStartTime()).isEqualTo(START);
        assertThat(change.getValue().getNewDate()).isNull();
        assertThat(change.getValue().getNewRoom()).isNull();

        verify(auditRecorder).record(eq(1L), eq("LECTURE_CANCELLED"), eq("LECTURE_SESSION"),
                eq(50L), contains("reason=Faculty on leave"));
        verify(notifier).notify(eq(lecture.getFaculty()), eq("Lecture cancelled"), anyString());
        verify(notifier).notifySectionStudents(eq(lecture.getSection()), eq("Lecture cancelled"),
                anyString());
    }

    @Test
    void cancelIsRejectedOnceAttendanceIsMarked() {
        when(lectureSessionRepository.findByIdForUpdate(50L))
                .thenReturn(Optional.of(lecture()));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(3L);

        assertThatThrownBy(() -> changeService.cancel(50L, "Too late", 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be cancelled");
        verify(lectureChangeRepository, never()).save(any());
    }

    @Test
    void cancelIsRejectedTwice() {
        LectureSession cancelled = lecture();
        cancelled.setStatus(LectureStatus.CANCELLED);
        cancelled.setCancelledReason("Faculty on leave");
        when(lectureSessionRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> changeService.cancel(50L, "Again", 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already cancelled");
        verify(lectureChangeRepository, never()).save(any());
    }

    @Test
    void cancelRequiresAReason() {
        when(lectureSessionRepository.findByIdForUpdate(50L))
                .thenReturn(Optional.of(lecture()));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(0L);

        assertThatThrownBy(() -> changeService.cancel(50L, "   ", 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("reason is required");
        verify(lectureChangeRepository, never()).save(any());
    }

    @Test
    void rescheduleMovesTheLectureAndKeepsThePreviousValues() {
        LectureSession lecture = lecture();
        when(lectureSessionRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lecture));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(0L);
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));

        LectureResponse response = changeService.reschedule(50L, new LectureRescheduleRequest(
                LocalDate.of(2026, 11, 12), LocalTime.of(14, 0), LocalTime.of(15, 0),
                "  Room 7  ", "  Room double booked  "), 1L);

        assertThat(response.sessionDate()).isEqualTo(LocalDate.of(2026, 11, 12));
        assertThat(response.startTime()).isEqualTo(LocalTime.of(14, 0));
        assertThat(response.room()).isEqualTo("Room 7");
        verify(scheduleGuard).requireNoConflict(lecture.getSection(), lecture.getFaculty(),
                "Room 7", LocalDate.of(2026, 11, 12), LocalTime.of(14, 0), LocalTime.of(15, 0),
                50L);

        ArgumentCaptor<LectureChange> change = ArgumentCaptor.captor();
        verify(lectureChangeRepository).save(change.capture());
        assertThat(change.getValue().getChangeType()).isEqualTo(LectureChangeType.RESCHEDULED);
        assertThat(change.getValue().getReason()).isEqualTo("Room double booked");
        assertThat(change.getValue().getPreviousDate()).isEqualTo(DATE);
        assertThat(change.getValue().getPreviousRoom()).isEqualTo(ROOM);
        assertThat(change.getValue().getNewDate()).isEqualTo(LocalDate.of(2026, 11, 12));
        assertThat(change.getValue().getNewRoom()).isEqualTo("Room 7");

        verify(auditRecorder).record(eq(1L), eq("LECTURE_RESCHEDULED"), eq("LECTURE_SESSION"),
                eq(50L), contains("reason=Room double booked"));
        verify(notifier).notifySectionStudents(eq(lecture.getSection()), eq("Lecture rescheduled"),
                contains("has been moved from 2026-11-09"));
    }

    @Test
    void rescheduleIntoAClashChangesNothing() {
        LectureSession lecture = lecture();
        when(lectureSessionRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lecture));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(0L);
        doThrow(new ConflictException("Room 7 is already in use: CS102 for section B"))
                .when(scheduleGuard)
                .requireNoConflict(any(), any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> changeService.reschedule(50L, new LectureRescheduleRequest(
                LocalDate.of(2026, 11, 12), LocalTime.of(14, 0), LocalTime.of(15, 0),
                "Room 7", "Room double booked"), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already in use");

        assertThat(lecture.getSessionDate()).isEqualTo(DATE);
        assertThat(lecture.getRoom()).isEqualTo(ROOM);
        verify(lectureChangeRepository, never()).save(any());
    }

    @Test
    void rescheduleOfACancelledLectureIsRejected() {
        LectureSession cancelled = lecture();
        cancelled.setStatus(LectureStatus.CANCELLED);
        cancelled.setCancelledReason("Faculty on leave");
        when(lectureSessionRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(cancelled));

        assertThatThrownBy(() -> changeService.reschedule(50L, new LectureRescheduleRequest(
                LocalDate.of(2026, 11, 12), LocalTime.of(14, 0), LocalTime.of(15, 0),
                "Room 7", "Moving it"), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cannot be rescheduled");
    }

    @Test
    void rescheduleIsRejectedOnceAttendanceIsMarked() {
        when(lectureSessionRepository.findByIdForUpdate(50L))
                .thenReturn(Optional.of(lecture()));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(1L);

        assertThatThrownBy(() -> changeService.reschedule(50L, new LectureRescheduleRequest(
                LocalDate.of(2026, 11, 12), LocalTime.of(14, 0), LocalTime.of(15, 0),
                "Room 7", "Moving it"), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cannot be moved");
    }

    @Test
    void rescheduleRejectsAnInvalidTimeBandOrAnEmptyReason() {
        when(lectureSessionRepository.findByIdForUpdate(50L))
                .thenReturn(Optional.of(lecture()));
        when(attendanceRecordRepository.countByLectureSessionId(50L)).thenReturn(0L);

        assertThatThrownBy(() -> changeService.reschedule(50L, new LectureRescheduleRequest(
                LocalDate.of(2026, 11, 12), LocalTime.of(15, 0), LocalTime.of(15, 0),
                "Room 7", "Moving it"), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("end time must be after");

        assertThatThrownBy(() -> changeService.reschedule(50L, new LectureRescheduleRequest(
                LocalDate.of(2026, 11, 12), LocalTime.of(14, 0), LocalTime.of(15, 0),
                "Room 7", "  "), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("reason is required");

        verify(lectureChangeRepository, never()).save(any());
    }

    @Test
    void historyRejectsACallerWhoCannotReadTheLecture() {
        AppUserDetails caller = principal(8L, RoleCode.STUDENT);
        doThrow(new ForbiddenOperationException("This lecture belongs to a different section."))
                .when(lectureService).get(50L, caller);

        assertThatThrownBy(() -> changeService.history(50L, caller))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("different section");
        verify(lectureChangeRepository, never())
                .findByLectureSessionIdOrderByCreatedAtDesc(any());
    }

    @Test
    void historyReturnsTheReasonAndThePreviousValuesNewestFirst() {
        AppUserDetails caller = principal(1L, RoleCode.TIMETABLE_COORDINATOR);
        LectureSession lecture = lecture();
        LectureChange change = new LectureChange();
        change.setId(70L);
        change.setLectureSession(lecture);
        change.setChangeType(LectureChangeType.RESCHEDULED);
        change.setReason("Room double booked");
        change.setPreviousDate(DATE);
        change.setPreviousStartTime(START);
        change.setPreviousEndTime(END);
        change.setPreviousRoom(ROOM);
        change.setNewDate(LocalDate.of(2026, 11, 12));
        change.setNewStartTime(LocalTime.of(14, 0));
        change.setNewEndTime(LocalTime.of(15, 0));
        change.setNewRoom("Room 7");
        change.setActor(account(1L, RoleCode.TIMETABLE_COORDINATOR));
        when(lectureChangeRepository.findByLectureSessionIdOrderByCreatedAtDesc(50L))
                .thenReturn(List.of(change));

        List<LectureChangeResponse> history = changeService.history(50L, caller);

        assertThat(history).hasSize(1);
        assertThat(history.get(0).changeType()).isEqualTo(LectureChangeType.RESCHEDULED);
        assertThat(history.get(0).previousRoom()).isEqualTo(ROOM);
        assertThat(history.get(0).newRoom()).isEqualTo("Room 7");
        assertThat(history.get(0).changedByName()).isEqualTo("User 1");
        verify(lectureService).get(50L, caller);
    }

    private static LectureSession lecture() {
        LectureSession lecture = new LectureSession();
        lecture.setId(50L);
        lecture.setSubject(subject());
        lecture.setSection(section());
        lecture.setFaculty(account(7L, RoleCode.FACULTY));
        lecture.setSessionDate(DATE);
        lecture.setStartTime(START);
        lecture.setEndTime(END);
        lecture.setRoom(ROOM);
        return lecture;
    }

    private static Subject subject() {
        Course course = new Course();
        course.setId(1L);
        course.setCode("BTECH");
        course.setName("B.Tech");

        Subject subject = new Subject();
        subject.setId(3L);
        subject.setCode("CS101");
        subject.setName("Data Structures");
        subject.setCourse(course);
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        subject.setActive(true);
        return subject;
    }

    private static Section section() {
        AcademicYear year = new AcademicYear();
        year.setId(9L);
        year.setCode("2026-2027");
        year.setStartDate(LocalDate.of(2026, 7, 1));
        year.setEndDate(LocalDate.of(2027, 6, 30));

        Course course = new Course();
        course.setId(1L);
        course.setCode("BTECH");
        course.setName("B.Tech");

        Batch batch = new Batch();
        batch.setId(6L);
        batch.setName("2026-2030");
        batch.setCourse(course);
        batch.setAcademicYear(year);
        batch.setSeatLimit(60);

        Section section = new Section();
        section.setId(4L);
        section.setName("A");
        section.setBatch(batch);
        section.setSeatLimit(30);
        section.setActive(true);
        return section;
    }

    private static UserAccount account(Long id, RoleCode roleCode) {
        Role role = new Role();
        role.setCode(roleCode.name());
        role.setName(roleCode.displayName());

        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername("user" + id);
        account.setEmail("user" + id + "@test.local");
        account.setFullName(RoleCode.FACULTY == roleCode ? "Faculty " + id : "User " + id);
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    private static AppUserDetails principal(Long id, RoleCode roleCode) {
        return AppUserDetails.from(account(id, roleCode));
    }
}
