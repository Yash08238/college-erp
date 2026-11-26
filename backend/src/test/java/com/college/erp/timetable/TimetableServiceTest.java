package com.college.erp.timetable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.service.AuditRecorder;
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
import com.college.erp.timetable.domain.Timetable;
import com.college.erp.timetable.domain.TimetableSlot;
import com.college.erp.timetable.domain.TimetableStatus;
import com.college.erp.timetable.dto.MyTimetableResponse;
import com.college.erp.timetable.dto.TimetableDetailResponse;
import com.college.erp.timetable.dto.TimetableRequest;
import com.college.erp.timetable.dto.TimetableResponse;
import com.college.erp.timetable.dto.TimetableSlotRequest;
import com.college.erp.timetable.dto.TimetableSlotResponse;
import com.college.erp.timetable.repository.TimetableRepository;
import com.college.erp.timetable.repository.TimetableSlotRepository;
import com.college.erp.timetable.service.TimetableConflictChecker;
import com.college.erp.timetable.service.TimetableService;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TimetableServiceTest {

    private static final int MONDAY = 1;
    private static final LocalTime START = LocalTime.of(10, 0);
    private static final LocalTime END = LocalTime.of(11, 0);
    private static final String ROOM = "Room 12";

    @Mock
    private TimetableRepository timetableRepository;

    @Mock
    private TimetableSlotRepository timetableSlotRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    @Mock
    private TimetableConflictChecker conflictChecker;

    @Mock
    private StudentContext studentContext;

    @Mock
    private TimetableWriteLock writeLock;

    @Mock
    private AuditRecorder auditRecorder;

    private TimetableService timetableService;

    @BeforeEach
    void setUp() {
        timetableService = new TimetableService(
                timetableRepository,
                timetableSlotRepository,
                sectionRepository,
                subjectRepository,
                userAccountRepository,
                facultySubjectAssignmentRepository,
                conflictChecker,
                studentContext,
                writeLock,
                auditRecorder);
    }

    @Test
    void createRejectsAnInactiveSection() {
        Section section = section(4L);
        section.setActive(false);
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section));

        assertThatThrownBy(() -> timetableService.create(new TimetableRequest(4L), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verify(timetableRepository, never()).save(any());
    }

    @Test
    void createRejectsASecondTimetableForTheSameSection() {
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(timetableRepository.existsBySectionId(4L)).thenReturn(true);

        assertThatThrownBy(() -> timetableService.create(new TimetableRequest(4L), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already has a timetable");
        verify(timetableRepository, never()).save(any());
    }

    @Test
    void createPersistsADraftUnderTheWriteLockAndAuditsIt() {
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(timetableRepository.existsBySectionId(4L)).thenReturn(false);
        when(timetableRepository.save(any(Timetable.class))).thenAnswer(invocation -> {
            Timetable saved = invocation.getArgument(0);
            saved.setId(30L);
            return saved;
        });

        TimetableResponse response =
                timetableService.create(new TimetableRequest(4L), 1L);

        assertThat(response.id()).isEqualTo(30L);
        assertThat(response.status()).isEqualTo(TimetableStatus.DRAFT);
        assertThat(response.sectionName()).isEqualTo("A");
        assertThat(response.academicYearCode()).isEqualTo("2026-2027");
        assertThat(response.slotCount()).isZero();
        verify(writeLock).acquire();
        verify(auditRecorder).record(eq(1L), eq("TIMETABLE_CREATED"), eq("TIMETABLE"), eq(30L), any());
    }

    @Test
    void addSlotRejectsAPublishedTimetable() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.PUBLISHED)));

        assertThatThrownBy(() -> timetableService.addSlot(30L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("published");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void addSlotRejectsASubjectFromAnotherCourse() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        Subject foreign = subject(3L, course(2L, "BSC", "B.Sc"));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> timetableService.addSlot(30L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("different course");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void addSlotRejectsAnInactiveSubject() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        Subject inactive = subject(3L, course(1L, "BTECH", "B.Tech"));
        inactive.setActive(false);
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> timetableService.addSlot(30L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void addSlotRejectsAnAccountThatIsNotFaculty() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        when(subjectRepository.findById(3L))
                .thenReturn(Optional.of(subject(3L, course(1L, "BTECH", "B.Tech"))));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.STUDENT)));

        assertThatThrownBy(() -> timetableService.addSlot(30L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("not an active faculty account");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void addSlotRejectsAFacultyMemberWithoutAnAllocation() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        when(subjectRepository.findById(3L))
                .thenReturn(Optional.of(subject(3L, course(1L, "BTECH", "B.Tech"))));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(false);

        assertThatThrownBy(() -> timetableService.addSlot(30L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not allocated");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void addSlotRejectsAnEndTimeThatIsNotAfterTheStart() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        when(subjectRepository.findById(3L))
                .thenReturn(Optional.of(subject(3L, course(1L, "BTECH", "B.Tech"))));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);

        TimetableSlotRequest request =
                new TimetableSlotRequest(3L, 7L, MONDAY, START, START, ROOM);
        assertThatThrownBy(() -> timetableService.addSlot(30L, request, 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("end time must be after");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void addSlotAsksTheConflictCheckerWithNoExclusionAndAuditsIt() {
        Section section = section(4L);
        Subject subject = subject(3L, course(1L, "BTECH", "B.Tech"));
        UserAccount faculty = account(7L, RoleCode.FACULTY);
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section, TimetableStatus.DRAFT)));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(userAccountRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);
        when(timetableSlotRepository.save(any(TimetableSlot.class))).thenAnswer(invocation -> {
            TimetableSlot saved = invocation.getArgument(0);
            saved.setId(55L);
            return saved;
        });

        TimetableSlotResponse response =
                timetableService.addSlot(30L, slotRequest(3L, 7L), 1L);

        assertThat(response.id()).isEqualTo(55L);
        assertThat(response.dayName()).isEqualTo("Monday");
        assertThat(response.room()).isEqualTo(ROOM);
        verify(conflictChecker).requireNoConflict(
                section, faculty, ROOM, MONDAY, START, END, null);
        verify(writeLock).acquire();
        verify(auditRecorder).record(
                eq(1L), eq("TIMETABLE_SLOT_ADDED"), eq("TIMETABLE_SLOT"), eq(55L), any());
    }

    @Test
    void addSlotIsRejectedWhenTheCheckerReportsAClash() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        when(subjectRepository.findById(3L))
                .thenReturn(Optional.of(subject(3L, course(1L, "BTECH", "B.Tech"))));
        when(userAccountRepository.findById(7L))
                .thenReturn(Optional.of(account(7L, RoleCode.FACULTY)));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);
        org.mockito.Mockito.doThrow(new ConflictException("Room 12 is already used by CS102."))
                .when(conflictChecker)
                .requireNoConflict(any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(),
                        any(), any(), any());

        assertThatThrownBy(() -> timetableService.addSlot(30L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already used");
        verify(timetableSlotRepository, never()).save(any());
    }

    @Test
    void updateSlotRejectsASlotThatBelongsToAnotherTimetable() {
        when(timetableRepository.findByIdForUpdate(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));
        when(timetableSlotRepository.findByIdAndTimetableId(55L, 30L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> timetableService.updateSlot(30L, 55L, slotRequest(3L, 7L), 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("55");
    }

    @Test
    void updateSlotExcludesItsOwnIdAndAuditsThePreviousValues() {
        Section section = section(4L);
        Subject subject = subject(3L, course(1L, "BTECH", "B.Tech"));
        UserAccount faculty = account(7L, RoleCode.FACULTY);
        Timetable timetable = timetable(30L, section, TimetableStatus.DRAFT);
        TimetableSlot slot = slot(55L, timetable, subject, faculty);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByIdAndTimetableId(55L, 30L))
                .thenReturn(Optional.of(slot));
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject));
        when(userAccountRepository.findById(7L)).thenReturn(Optional.of(faculty));
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        7L, 3L, 4L, 9L))
                .thenReturn(true);
        when(timetableSlotRepository.save(any(TimetableSlot.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        timetableService.updateSlot(30L, 55L,
                new TimetableSlotRequest(3L, 7L, 2, LocalTime.of(9, 0), LocalTime.of(10, 0), ROOM),
                1L);

        verify(conflictChecker).requireNoConflict(
                section, faculty, ROOM, 2, LocalTime.of(9, 0), LocalTime.of(10, 0), 55L);
        verify(auditRecorder).record(eq(1L), eq("TIMETABLE_SLOT_UPDATED"), eq("TIMETABLE_SLOT"),
                eq(55L), any());
    }

    @Test
    void removeSlotDeletesTheSlotAndAuditsIt() {
        Section section = section(4L);
        Timetable timetable = timetable(30L, section, TimetableStatus.DRAFT);
        TimetableSlot slot = slot(55L, timetable,
                subject(3L, course(1L, "BTECH", "B.Tech")), account(7L, RoleCode.FACULTY));
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByIdAndTimetableId(55L, 30L))
                .thenReturn(Optional.of(slot));

        timetableService.removeSlot(30L, 55L, 1L);

        verify(timetableSlotRepository).delete(slot);
        verify(auditRecorder).record(eq(1L), eq("TIMETABLE_SLOT_REMOVED"), eq("TIMETABLE_SLOT"),
                eq(55L), any());
    }

    @Test
    void listRejectsAnUnknownStatusFilter() {
        assertThatThrownBy(() -> timetableService.list(0, 20, null, null, "ARCHIVED", null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Unknown timetable status");
    }

    @Test
    void aStudentWithoutAPublishedTimetableGetsTheSectionButNoWeek() {
        when(studentContext.requireActiveSectionId(8L)).thenReturn(4L);
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section(4L)));
        when(timetableRepository.findBySectionId(4L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.DRAFT)));

        MyTimetableResponse response =
                timetableService.readMine(principal(8L, RoleCode.STUDENT));

        assertThat(response.audience()).isEqualTo("STUDENT");
        assertThat(response.published()).isFalse();
        assertThat(response.sectionName()).isEqualTo("A");
        assertThat(response.slots()).isEmpty();
        verify(timetableSlotRepository, never())
                .findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(any());
    }

    @Test
    void aStudentSeesTheWeekOnceItIsPublished() {
        Section section = section(4L);
        Timetable timetable = timetable(30L, section, TimetableStatus.PUBLISHED);
        TimetableSlot slot = slot(55L, timetable,
                subject(3L, course(1L, "BTECH", "B.Tech")), account(7L, RoleCode.FACULTY));
        when(studentContext.requireActiveSectionId(8L)).thenReturn(4L);
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section));
        when(timetableRepository.findBySectionId(4L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot));

        MyTimetableResponse response =
                timetableService.readMine(principal(8L, RoleCode.STUDENT));

        assertThat(response.published()).isTrue();
        assertThat(response.slots()).hasSize(1);
        assertThat(response.courseName()).isEqualTo("B.Tech");
    }

    @Test
    void aFacultyMemberGetsOnlyTheirOwnPublishedSlots() {
        Timetable timetable = timetable(30L, section(4L), TimetableStatus.PUBLISHED);
        TimetableSlot slot = slot(55L, timetable,
                subject(3L, course(1L, "BTECH", "B.Tech")), account(7L, RoleCode.FACULTY));
        when(timetableSlotRepository.findByFacultyIdAndTimetableStatus(
                7L, TimetableStatus.PUBLISHED)).thenReturn(List.of(slot));

        MyTimetableResponse response =
                timetableService.readMine(principal(7L, RoleCode.FACULTY));

        assertThat(response.audience()).isEqualTo("FACULTY");
        assertThat(response.published()).isTrue();
        assertThat(response.sectionName()).isNull();
        assertThat(response.slots()).hasSize(1);
    }

    @Test
    void readMineRejectsARoleWithoutAPersonalTimetable() {
        assertThatThrownBy(() -> timetableService.readMine(
                principal(2L, RoleCode.ADMISSION_OFFICER)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("Only students and faculty");
    }

    @Test
    void aStudentCannotReadAnotherSectionsTimetable() {
        Timetable timetable = timetable(30L, section(4L), TimetableStatus.PUBLISHED);
        when(timetableRepository.findById(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of());
        when(studentContext.requireActiveSectionId(8L)).thenReturn(99L);

        assertThatThrownBy(() -> timetableService.get(
                30L, principal(8L, RoleCode.STUDENT)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("different section");
    }

    @Test
    void aStudentCannotReadAnUnpublishedTimetable() {
        Timetable timetable = timetable(30L, section(4L), TimetableStatus.DRAFT);
        when(timetableRepository.findById(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of());
        when(studentContext.requireActiveSectionId(8L)).thenReturn(4L);

        assertThatThrownBy(() -> timetableService.get(
                30L, principal(8L, RoleCode.STUDENT)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("not been published");
    }

    @Test
    void aFacultyMemberOnlySeesTheirOwnSlotsInTheDetail() {
        Timetable timetable = timetable(30L, section(4L), TimetableStatus.PUBLISHED);
        TimetableSlot own = slot(55L, timetable,
                subject(3L, course(1L, "BTECH", "B.Tech")), account(7L, RoleCode.FACULTY));
        TimetableSlot foreign = slot(56L, timetable,
                subject(3L, course(1L, "BTECH", "B.Tech")), account(9L, RoleCode.FACULTY));
        when(timetableRepository.findById(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(own, foreign));

        TimetableDetailResponse response =
                timetableService.get(30L, principal(7L, RoleCode.FACULTY));

        assertThat(response.slots()).hasSize(1);
        assertThat(response.slots().get(0).id()).isEqualTo(55L);
        assertThat(response.timetable().slotCount()).isEqualTo(2);
    }

    @Test
    void theDetailIsRejectedForARoleWithoutTimetableAccess() {
        when(timetableRepository.findById(30L))
                .thenReturn(Optional.of(timetable(30L, section(4L), TimetableStatus.PUBLISHED)));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of());

        assertThatThrownBy(() -> timetableService.get(
                30L, principal(2L, RoleCode.ADMISSION_OFFICER)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("cannot read timetables");
    }

    private static TimetableSlotRequest slotRequest(Long subjectId, Long facultyUserId) {
        return new TimetableSlotRequest(subjectId, facultyUserId, MONDAY, START, END, ROOM);
    }

    private static Course course(Long id, String code, String name) {
        Course course = new Course();
        course.setId(id);
        course.setCode(code);
        course.setName(name);
        course.setSemesterCount(8);
        return course;
    }

    private static Section section(Long id) {
        AcademicYear year = new AcademicYear();
        year.setId(9L);
        year.setCode("2026-2027");
        year.setStartDate(LocalDate.of(2026, 7, 1));
        year.setEndDate(LocalDate.of(2027, 6, 30));

        Batch batch = new Batch();
        batch.setId(6L);
        batch.setName("2026-2030");
        batch.setCourse(course(1L, "BTECH", "B.Tech"));
        batch.setAcademicYear(year);
        batch.setSeatLimit(60);

        Section section = new Section();
        section.setId(id);
        section.setName("A");
        section.setBatch(batch);
        section.setSeatLimit(30);
        section.setActive(true);
        return section;
    }

    private static Subject subject(Long id, Course course) {
        Subject subject = new Subject();
        subject.setId(id);
        subject.setCode("CS101");
        subject.setName("Data Structures");
        subject.setCourse(course);
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        subject.setActive(true);
        return subject;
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

    private static Timetable timetable(Long id, Section section, TimetableStatus status) {
        Timetable timetable = new Timetable();
        timetable.setId(id);
        timetable.setSection(section);
        timetable.setStatus(status);
        return timetable;
    }

    private static TimetableSlot slot(
            Long id, Timetable timetable, Subject subject, UserAccount faculty) {
        TimetableSlot slot = new TimetableSlot();
        slot.setId(id);
        slot.setTimetable(timetable);
        slot.setSubject(subject);
        slot.setFaculty(faculty);
        slot.setDayOfWeek(MONDAY);
        slot.setStartTime(START);
        slot.setEndTime(END);
        slot.setRoom(ROOM);
        return slot;
    }

    private static AppUserDetails principal(Long id, RoleCode roleCode) {
        return AppUserDetails.from(account(id, roleCode));
    }
}
