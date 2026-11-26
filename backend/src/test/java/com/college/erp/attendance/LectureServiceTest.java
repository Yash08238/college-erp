package com.college.erp.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.dto.LectureRequest;
import com.college.erp.attendance.dto.LectureResponse;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.attendance.service.LectureScheduleGuard;
import com.college.erp.attendance.service.LectureService;
import com.college.erp.attendance.service.StudentContext;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.locking.TimetableWriteLock;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LectureServiceTest {

    private static final LocalDate SESSION_DATE = LocalDate.of(2026, 11, 9);
    private static final LocalTime START = LocalTime.of(10, 0);
    private static final LocalTime END = LocalTime.of(11, 0);

    @Mock
    private LectureSessionRepository lectureSessionRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    @Mock
    private StudentContext studentContext;

    @Mock
    private AuditRecorder auditRecorder;

    @Mock
    private LectureScheduleGuard scheduleGuard;

    @Mock
    private TimetableWriteLock writeLock;

    private LectureService lectureService;

    @BeforeEach
    void setUp() {
        lectureService = new LectureService(
                lectureSessionRepository,
                subjectRepository,
                sectionRepository,
                userAccountRepository,
                facultySubjectAssignmentRepository,
                studentContext,
                auditRecorder,
                scheduleGuard,
                writeLock);
    }

    @Test
    void createSchedulesALectureForAnAllocatedFacultyMember() {
        Subject subject = subject(3L);
        Section section = section(4L);
        UserAccount faculty = account(7L, RoleCode.FACULTY);
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section));
        when(userAccountRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);
        when(lectureSessionRepository.save(any(LectureSession.class)))
                .thenAnswer(invocation -> {
                    LectureSession saved = invocation.getArgument(0);
                    saved.setId(50L);
                    return saved;
                });

        LectureResponse response = lectureService.create(
                new LectureRequest(3L, 4L, 7L, SESSION_DATE, START, END, "  Room 12  "), 1L);

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.subjectCode()).isEqualTo("CS101");
        assertThat(response.sectionName()).isEqualTo("A");
        assertThat(response.batchName()).isEqualTo("2026-2030");
        assertThat(response.facultyName()).isEqualTo("Faculty 7");
        assertThat(response.room()).isEqualTo("Room 12");
        verify(writeLock).acquire();
        verify(scheduleGuard).requireNoConflict(
                section, faculty, "Room 12", SESSION_DATE, START, END, null);
        verify(auditRecorder).record(
                eq(1L), eq("LECTURE_CREATED"), eq("LECTURE_SESSION"), eq(50L), any());
    }

    @Test
    void createRejectsAnInactiveSubject() {
        Subject subject = subject(3L);
        subject.setActive(false);
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));

        assertThatThrownBy(() -> lectureService.create(request(), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verify(lectureSessionRepository, never()).save(any());
    }

    @Test
    void createRejectsAnAccountThatIsNotFaculty() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L)));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.STUDENT)));

        assertThatThrownBy(() -> lectureService.create(request(), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("not an active faculty account");
        verify(lectureSessionRepository, never()).save(any());
    }

    @Test
    void createRejectsAFacultyMemberWithoutAnAllocation() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L)));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(false);

        assertThatThrownBy(() -> lectureService.create(request(), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not allocated");
        verify(lectureSessionRepository, never()).save(any());
    }

    @Test
    void createRejectsAClashReportedByTheScheduleGuard() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L)));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);
        org.mockito.Mockito.doThrow(new ConflictException(
                        "Room 12 is already booked 2026-11-09 10:30-11:30."))
                .when(scheduleGuard)
                .requireNoConflict(
                        any(), any(), any(), any(), any(), any(), any());

        assertThatThrownBy(() -> lectureService.create(request(), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already booked");
        verify(lectureSessionRepository, never()).save(any());
    }

    @Test
    void createRejectsAnEndTimeThatIsNotAfterTheStart() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L)));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);

        assertThatThrownBy(() -> lectureService.create(
                new LectureRequest(3L, 4L, 7L, SESSION_DATE, START, START, "Room 12"), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("end time must be after");
        verify(lectureSessionRepository, never()).save(any());
    }

    @Test
    void facultyScopeIgnoresAForeignFacultyFilter() {
        LectureService.ListScope scope = lectureService.resolveScope(
                99L, 4L, principal(7L, RoleCode.FACULTY));

        assertThat(scope.facultyUserId()).isEqualTo(7L);
        assertThat(scope.sectionId()).isEqualTo(4L);
    }

    @Test
    void studentScopeIsPinnedToTheActiveEnrollmentSection() {
        when(studentContext.requireActiveSectionId(8L)).thenReturn(4L);

        LectureService.ListScope scope = lectureService.resolveScope(
                99L, 55L, principal(8L, RoleCode.STUDENT));

        assertThat(scope.sectionId()).isEqualTo(4L);
        assertThat(scope.facultyUserId()).isEqualTo(99L);
    }

    @Test
    void unrelatedRolesCannotListLectures() {
        assertThatThrownBy(() -> lectureService.resolveScope(
                null, null, principal(2L, RoleCode.ADMISSION_OFFICER)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void getRejectsAnotherFacultyMembersLecture() {
        when(lectureSessionRepository.findById(50L)).thenReturn(Optional.of(lecture(50L)));

        assertThatThrownBy(() -> lectureService.get(50L, principal(8L, RoleCode.FACULTY)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not the faculty member");
    }

    @Test
    void getAllowsTheTimetableCoordinator() {
        when(lectureSessionRepository.findById(50L)).thenReturn(Optional.of(lecture(50L)));

        LectureResponse response = lectureService.get(
                50L, principal(2L, RoleCode.TIMETABLE_COORDINATOR));

        assertThat(response.id()).isEqualTo(50L);
    }

    @Test
    void lockForMarkingTakesTheRowLockAndReportsAMissingLectureAsNotFound() {
        LectureSession lecture = lecture(50L);
        when(lectureSessionRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(lecture));

        lectureService.lockForMarking(lecture);

        verify(lectureSessionRepository).findByIdForUpdate(50L);
        assertThatThrownBy(() -> lectureService.lockForMarking(lecture(51L)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("51");
    }

    private LectureRequest request() {
        return new LectureRequest(3L, 4L, 7L, SESSION_DATE, START, END, "Room 12");
    }

    private static LectureSession lecture(Long id) {
        LectureSession lecture = new LectureSession();
        lecture.setId(id);
        lecture.setSubject(subject(3L));
        lecture.setSection(section(4L));
        lecture.setFaculty(account(7L, RoleCode.FACULTY));
        lecture.setSessionDate(SESSION_DATE);
        lecture.setStartTime(START);
        lecture.setEndTime(END);
        lecture.setRoom("Room 12");
        return lecture;
    }

    private static Subject subject(Long id) {
        Subject subject = new Subject();
        subject.setId(id);
        subject.setCode("CS101");
        subject.setName("Data Structures");
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        subject.setActive(true);
        return subject;
    }

    private static Section section(Long id) {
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
        section.setId(id);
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
        account.setFullName(
                roleCode == RoleCode.FACULTY ? "Faculty " + id : "User " + id);
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    private static AppUserDetails principal(Long id, RoleCode roleCode) {
        return AppUserDetails.from(account(id, roleCode));
    }
}
