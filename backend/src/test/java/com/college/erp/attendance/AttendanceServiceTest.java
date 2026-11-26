package com.college.erp.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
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
import com.college.erp.attendance.dto.MarkAttendanceRequest;
import com.college.erp.attendance.dto.MarkItemRequest;
import com.college.erp.attendance.repository.AttendanceCorrectionRepository;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.attendance.service.AttendanceService;
import com.college.erp.attendance.service.LectureService;
import com.college.erp.attendance.service.LowAttendanceNotifier;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AttendanceServiceTest {

    @Mock
    private LectureService lectureService;

    @Mock
    private AttendanceRecordRepository attendanceRecordRepository;

    @Mock
    private AttendanceCorrectionRepository attendanceCorrectionRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private AuditRecorder auditRecorder;

    @Mock
    private LowAttendanceNotifier lowAttendanceNotifier;

    private AttendanceService attendanceService;

    @BeforeEach
    void setUp() {
        attendanceService = new AttendanceService(
                lectureService,
                attendanceRecordRepository,
                attendanceCorrectionRepository,
                enrollmentRepository,
                userAccountRepository,
                auditRecorder,
                lowAttendanceNotifier);
    }

    @Test
    void markRejectsAFacultyMemberWhoDoesNotTeachTheLecture() {
        LectureSession lecture = lecture();
        when(lectureService.require(100L)).thenReturn(lecture);

        assertThatThrownBy(() -> attendanceService.mark(
                100L, new MarkAttendanceRequest(List.of(
                        new MarkItemRequest(5L, AttendanceStatus.PRESENT))),
                principal(8L, RoleCode.FACULTY)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Only the faculty member assigned");
        verifyNoInteractions(attendanceRecordRepository);
        verifyNoInteractions(lowAttendanceNotifier);
    }

    @Test
    void markRejectsAnAdminEvenThoughTheRolePassesTheControllerGate() {
        when(lectureService.require(100L)).thenReturn(lecture());

        assertThatThrownBy(() -> attendanceService.mark(
                100L, new MarkAttendanceRequest(List.of(
                        new MarkItemRequest(5L, AttendanceStatus.PRESENT))),
                principal(1L, RoleCode.SUPER_ADMIN)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void markRejectsASectionWithoutActiveStudents() {
        when(lectureService.require(100L)).thenReturn(lecture());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(List.of());

        assertThatThrownBy(() -> attendanceService.mark(
                100L, new MarkAttendanceRequest(List.of(
                        new MarkItemRequest(5L, AttendanceStatus.PRESENT))),
                principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no active students");
    }

    @Test
    void markRejectsACancelledLecture() {
        LectureSession cancelled = lecture();
        cancelled.setStatus(LectureStatus.CANCELLED);
        cancelled.setCancelledReason("Faculty on leave");
        cancelled.setCancelledAt(Instant.now());
        when(lectureService.require(100L)).thenReturn(cancelled);

        assertThatThrownBy(() -> attendanceService.mark(
                100L, completeRequest(), principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("cancelled");
        verifyNoInteractions(attendanceRecordRepository);
    }

    @Test
    void markRejectsASecondMarkingOfTheSameLecture() {
        when(lectureService.require(100L)).thenReturn(lecture());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(List.of(enrollment(5L), enrollment(6L)));
        when(attendanceRecordRepository.countByLectureSessionId(100L)).thenReturn(2L);

        assertThatThrownBy(() -> attendanceService.mark(
                100L, completeRequest(), principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already marked");
        verify(attendanceRecordRepository, never()).saveAll(any());
    }

    @Test
    void markRejectsADuplicateStudent() {
        when(lectureService.require(100L)).thenReturn(lecture());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(List.of(enrollment(5L), enrollment(6L)));
        when(attendanceRecordRepository.countByLectureSessionId(100L)).thenReturn(0L);

        MarkAttendanceRequest request = new MarkAttendanceRequest(List.of(
                new MarkItemRequest(5L, AttendanceStatus.PRESENT),
                new MarkItemRequest(5L, AttendanceStatus.ABSENT),
                new MarkItemRequest(6L, AttendanceStatus.PRESENT)));

        assertThatThrownBy(() -> attendanceService.mark(
                100L, request, principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("more than once");
        verify(attendanceRecordRepository, never()).saveAll(any());
    }

    @Test
    void markRejectsAStudentOutsideTheSection() {
        when(lectureService.require(100L)).thenReturn(lecture());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(List.of(enrollment(5L), enrollment(6L)));
        when(attendanceRecordRepository.countByLectureSessionId(100L)).thenReturn(0L);

        MarkAttendanceRequest request = new MarkAttendanceRequest(List.of(
                new MarkItemRequest(5L, AttendanceStatus.PRESENT),
                new MarkItemRequest(6L, AttendanceStatus.PRESENT),
                new MarkItemRequest(99L, AttendanceStatus.PRESENT)));

        assertThatThrownBy(() -> attendanceService.mark(
                100L, request, principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("not actively enrolled");
        verify(attendanceRecordRepository, never()).saveAll(any());
    }

    @Test
    void markRejectsAnIncompleteRoster() {
        when(lectureService.require(100L)).thenReturn(lecture());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(List.of(enrollment(5L), enrollment(6L)));
        when(attendanceRecordRepository.countByLectureSessionId(100L)).thenReturn(0L);

        MarkAttendanceRequest request = new MarkAttendanceRequest(List.of(
                new MarkItemRequest(5L, AttendanceStatus.PRESENT)));

        assertThatThrownBy(() -> attendanceService.mark(
                100L, request, principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("STU-2026-000006");
        verify(attendanceRecordRepository, never()).saveAll(any());
    }

    @Test
    void markStoresOneRecordPerStudentAuditsAndFlags() {
        LectureSession lecture = lecture();
        List<Enrollment> roster = List.of(enrollment(5L), enrollment(6L));
        when(lectureService.require(100L)).thenReturn(lecture);
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(roster);
        when(attendanceRecordRepository.countByLectureSessionId(100L)).thenReturn(0L);
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));

        AtomicReference<List<AttendanceRecord>> stored = new AtomicReference<>(List.of());
        when(attendanceRecordRepository.saveAll(any())).thenAnswer(invocation -> {
            List<AttendanceRecord> records = invocation.getArgument(0);
            records.forEach(record -> record.setId(record.getStudent().getId() + 1000));
            stored.set(records);
            return records;
        });
        when(attendanceRecordRepository.findByLectureSessionId(100L))
                .thenAnswer(invocation -> stored.get());

        LectureAttendanceResponse response = attendanceService.mark(
                100L, completeRequest(), principal(7L, RoleCode.FACULTY));

        assertThat(stored.get()).hasSize(2);
        assertThat(stored.get()).extracting(AttendanceRecord::getStatus)
                .containsExactly(AttendanceStatus.PRESENT, AttendanceStatus.ABSENT);
        assertThat(stored.get()).allSatisfy(record -> {
            assertThat(record.getLectureSession()).isSameAs(lecture);
            assertThat(record.getMarkedBy().getId()).isEqualTo(7L);
            assertThat(record.getMarkedAt()).isNotNull();
        });
        assertThat(response.marked()).isTrue();
        assertThat(response.entries()).hasSize(2);
        verify(auditRecorder).record(
                eq(7L), eq("ATTENDANCE_MARKED"), eq("LECTURE_SESSION"), eq(100L),
                org.mockito.ArgumentMatchers.contains("present=1, absent=1, late=0"));
        verify(lowAttendanceNotifier).refresh(List.of(5L, 6L));
    }

    @Test
    void correctRequiresAReason() {
        when(attendanceRecordRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(record()));

        assertThatThrownBy(() -> attendanceService.correct(
                200L, new AttendanceCorrectionRequest(AttendanceStatus.ABSENT, "   "),
                principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("requires a reason");
        verify(attendanceCorrectionRepository, never()).save(any());
    }

    @Test
    void correctRejectsTheSuperAdminEvenThoughTheRolePassesTheControllerGate() {
        when(attendanceRecordRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(record()));

        assertThatThrownBy(() -> attendanceService.correct(
                200L, new AttendanceCorrectionRequest(AttendanceStatus.ABSENT, "Admin override"),
                principal(1L, RoleCode.SUPER_ADMIN)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Only the faculty member assigned");
        verify(attendanceCorrectionRepository, never()).save(any());
        verifyNoInteractions(lowAttendanceNotifier);
    }

    @Test
    void correctRejectsAnUnchangedStatus() {
        when(attendanceRecordRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(record()));

        assertThatThrownBy(() -> attendanceService.correct(
                200L, new AttendanceCorrectionRequest(AttendanceStatus.PRESENT, "Wrong entry"),
                principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("same as the current status");
        verify(attendanceCorrectionRepository, never()).save(any());
    }

    @Test
    void correctStoresHistoryUpdatesTheRecordAndAudits() {
        AttendanceRecord record = record();
        when(attendanceRecordRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(record));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));

        AttendanceRecordResponse response = attendanceService.correct(
                200L,
                new AttendanceCorrectionRequest(AttendanceStatus.ABSENT, "  Medical leave  "),
                principal(7L, RoleCode.FACULTY));

        ArgumentCaptor<AttendanceCorrection> correction =
                ArgumentCaptor.forClass(AttendanceCorrection.class);
        verify(attendanceCorrectionRepository).save(correction.capture());
        assertThat(correction.getValue().getPreviousStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(correction.getValue().getNewStatus()).isEqualTo(AttendanceStatus.ABSENT);
        assertThat(correction.getValue().getReason()).isEqualTo("Medical leave");
        assertThat(correction.getValue().getCorrectedBy().getId()).isEqualTo(7L);
        assertThat(record.getStatus()).isEqualTo(AttendanceStatus.ABSENT);
        assertThat(record.getMarkedBy().getId()).isEqualTo(7L);
        assertThat(response.status()).isEqualTo(AttendanceStatus.ABSENT);
        verify(auditRecorder).record(
                eq(7L), eq("ATTENDANCE_CORRECTED"), eq("ATTENDANCE_RECORD"), eq(200L),
                org.mockito.ArgumentMatchers.contains("PRESENT -> ABSENT"));
        verify(lowAttendanceNotifier).refresh(List.of(5L));
    }

    @Test
    void correctRejectsAnotherFacultyMember() {
        when(attendanceRecordRepository.findByIdForUpdate(200L)).thenReturn(Optional.of(record()));

        assertThatThrownBy(() -> attendanceService.correct(
                200L, new AttendanceCorrectionRequest(AttendanceStatus.ABSENT, "Wrong entry"),
                principal(8L, RoleCode.FACULTY)))
                .isInstanceOf(ForbiddenOperationException.class);
        verify(attendanceCorrectionRepository, never()).save(any());
    }

    @Test
    void correctRejectsAnUnknownRecord() {
        when(attendanceRecordRepository.findByIdForUpdate(200L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> attendanceService.correct(
                200L, new AttendanceCorrectionRequest(AttendanceStatus.ABSENT, "Wrong entry"),
                principal(7L, RoleCode.FACULTY)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rosterRejectsAStudent() {
        when(lectureService.require(100L)).thenReturn(lecture());

        assertThatThrownBy(() -> attendanceService.roster(
                100L, principal(5L, RoleCode.STUDENT)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void rosterReturnsUnmarkedEntriesBeforeMarking() {
        when(lectureService.require(100L)).thenReturn(lecture());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(
                4L, EnrollmentStatus.ACTIVE)).thenReturn(List.of(enrollment(5L)));
        when(attendanceRecordRepository.findByLectureSessionId(100L)).thenReturn(List.of());

        LectureAttendanceResponse response = attendanceService.roster(
                100L, principal(7L, RoleCode.FACULTY));

        assertThat(response.marked()).isFalse();
        assertThat(response.entries()).hasSize(1);
        assertThat(response.entries().get(0).status()).isNull();
        assertThat(response.entries().get(0).recordId()).isNull();
        verify(attendanceRecordRepository, never()).saveAll(any());
    }

    private static MarkAttendanceRequest completeRequest() {
        return new MarkAttendanceRequest(List.of(
                new MarkItemRequest(5L, AttendanceStatus.PRESENT),
                new MarkItemRequest(6L, AttendanceStatus.ABSENT)));
    }

    private static LectureSession lecture() {
        LectureSession lecture = new LectureSession();
        lecture.setId(100L);
        lecture.setSubject(subject());
        lecture.setSection(section());
        lecture.setFaculty(account(7L, RoleCode.FACULTY));
        lecture.setSessionDate(LocalDate.of(2026, 11, 9));
        lecture.setStartTime(LocalTime.of(10, 0));
        lecture.setEndTime(LocalTime.of(11, 0));
        lecture.setRoom("Room 12");
        return lecture;
    }

    private static AttendanceRecord record() {
        AttendanceRecord record = new AttendanceRecord();
        record.setId(200L);
        record.setLectureSession(lecture());
        record.setStudent(student(5L));
        record.setStatus(AttendanceStatus.PRESENT);
        record.setMarkedBy(account(7L, RoleCode.FACULTY));
        record.setMarkedAt(Instant.parse("2026-11-09T10:05:00Z"));
        return record;
    }

    private static Enrollment enrollment(Long studentId) {
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student(studentId));
        enrollment.setSection(section());
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        return enrollment;
    }

    private static Student student(Long id) {
        Student student = new Student();
        student.setId(id);
        student.setEnrollmentNumber(String.format("STU-2026-%06d", id));
        student.setFullName("Student " + id);
        student.setUser(account(id + 100, RoleCode.STUDENT));
        return student;
    }

    private static Subject subject() {
        Subject subject = new Subject();
        subject.setId(3L);
        subject.setCode("CS101");
        subject.setName("Data Structures");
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
        year.setCurrent(true);
        year.setActive(true);

        Batch batch = new Batch();
        batch.setId(6L);
        batch.setName("2026-2030");
        batch.setAcademicYear(year);
        batch.setSeatLimit(60);
        batch.setActive(true);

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
        account.setFullName("User " + id);
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    private static AppUserDetails principal(Long id, RoleCode roleCode) {
        return AppUserDetails.from(account(id, roleCode));
    }
}
