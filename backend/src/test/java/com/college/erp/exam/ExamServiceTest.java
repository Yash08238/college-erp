package com.college.erp.exam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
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
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.dto.ExamRequest;
import com.college.erp.exam.dto.ExamResponse;
import com.college.erp.exam.repository.ExamRepository;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.exam.service.ExamService;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExamServiceTest {

    private static final Long FACULTY_ID = 7L;

    @Mock
    private ExamRepository examRepository;

    @Mock
    private ExamResultRepository examResultRepository;

    @Mock
    private SubjectRepository subjectRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    @Mock
    private AuditRecorder auditRecorder;

    private ExamService examService;

    @BeforeEach
    void setUp() {
        examService = new ExamService(
                examRepository,
                examResultRepository,
                subjectRepository,
                sectionRepository,
                facultySubjectAssignmentRepository,
                auditRecorder);
    }

    @Test
    void createRejectsAnInactiveSection() {
        Section section = section();
        section.setActive(false);
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L, course())));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section));

        assertThatThrownBy(() -> examService.create(request(3L, 4L, "50", "20"), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");
        verify(examRepository, never()).save(any());
    }

    @Test
    void createRejectsASubjectFromAnotherCourse() {
        Course otherCourse = course(2L, "BSC", "B.Sc");
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L, otherCourse)));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section()));

        assertThatThrownBy(() -> examService.create(request(3L, 4L, "50", "20"), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("not to the section's course");
        verify(examRepository, never()).save(any());
    }

    @Test
    void createRejectsPassMarksAboveTheMaximum() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L, course())));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section()));

        assertThatThrownBy(() -> examService.create(request(3L, 4L, "50", "60"), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("cannot exceed the maximum");
        verify(examRepository, never()).save(any());
    }

    @Test
    void createRejectsANonPositiveMaximum() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L, course())));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section()));

        assertThatThrownBy(() -> examService.create(
                new ExamRequest(3L, 4L, "Mid term", new BigDecimal("0.00"), new BigDecimal("0.00")),
                1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("greater than zero");
        verify(examRepository, never()).save(any());
    }

    @Test
    void createRejectsADuplicateName() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L, course())));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section()));
        when(examRepository.existsBySubjectIdAndSectionIdAndNameIgnoreCase(
                3L, 4L, "Mid term")).thenReturn(true);

        assertThatThrownBy(() -> examService.create(request(3L, 4L, "50", "20"), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(examRepository, never()).save(any());
    }

    @Test
    void createTrimsTheNameAndAuditsTheSetup() {
        when(subjectRepository.findById(3L)).thenReturn(Optional.of(subject(3L, course())));
        when(sectionRepository.findById(4L)).thenReturn(Optional.of(section()));
        when(examRepository.save(any(Exam.class))).thenAnswer(invocation -> {
            Exam saved = invocation.getArgument(0);
            saved.setId(21L);
            return saved;
        });

        ExamResponse response = examService.create(
                new ExamRequest(3L, 4L, "  Mid term  ", new BigDecimal("50"), new BigDecimal("20")),
                1L);

        assertThat(response.id()).isEqualTo(21L);
        assertThat(response.name()).isEqualTo("Mid term");
        assertThat(response.maxMarks()).isEqualByComparingTo("50.00");
        assertThat(response.passMarks()).isEqualByComparingTo("20.00");
        assertThat(response.published()).isFalse();
        verify(auditRecorder).record(
                eq(1L), eq("EXAM_CREATED"), eq("EXAM"), eq(21L), contains("Mid term"));
    }

    @Test
    void aFacultyMemberWithoutAnActiveAllocationCannotReadTheExam() {
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        FACULTY_ID, 3L, 4L, 9L))
                .thenReturn(false);

        Exam exam = exam(subject(3L, course()), section());
        assertThatThrownBy(() -> examService.requireReadable(
                exam, principal(FACULTY_ID, RoleCode.FACULTY)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("allocated");
    }

    @Test
    void anAllocatedFacultyMemberMayReadAndAnAdministratorAlwaysMay() {
        when(facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        FACULTY_ID, 3L, 4L, 9L))
                .thenReturn(true);

        Exam exam = exam(subject(3L, course()), section());
        examService.requireReadable(exam, principal(FACULTY_ID, RoleCode.FACULTY));
        examService.requireReadable(exam, principal(1L, RoleCode.SUPER_ADMIN));
    }

    @Test
    void aStudentCannotReadAnExam() {
        Exam exam = exam(subject(3L, course()), section());
        assertThatThrownBy(() -> examService.requireReadable(
                exam, principal(8L, RoleCode.STUDENT)))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void onlyAnAllocatedFacultyMemberMayEnterMarks() {
        Exam exam = exam(subject(3L, course()), section());
        assertThatThrownBy(() -> examService.requireAllocatedFaculty(
                exam, principal(1L, RoleCode.SUPER_ADMIN)))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("allocated");
        verify(facultySubjectAssignmentRepository, never())
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        anyLong(), anyLong(), anyLong(), anyLong());
    }

    private static ExamRequest request(Long subjectId, Long sectionId, String max, String pass) {
        return new ExamRequest(subjectId, sectionId, "Mid term",
                new BigDecimal(max), new BigDecimal(pass));
    }

    private static Exam exam(Subject subject, Section section) {
        Exam exam = new Exam();
        exam.setId(21L);
        exam.setSubject(subject);
        exam.setSection(section);
        exam.setName("Mid term");
        exam.setMaxMarks(new BigDecimal("50.00"));
        exam.setPassMarks(new BigDecimal("20.00"));
        return exam;
    }

    private static Course course() {
        return course(1L, "BTECH", "B.Tech");
    }

    private static Course course(Long id, String code, String name) {
        Course course = new Course();
        course.setId(id);
        course.setCode(code);
        course.setName(name);
        course.setSemesterCount(8);
        course.setActive(true);
        return course;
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

    private static Section section() {
        AcademicYear year = new AcademicYear();
        year.setId(9L);
        year.setCode("2026-2027");
        year.setStartDate(LocalDate.of(2026, 7, 1));
        year.setEndDate(LocalDate.of(2027, 6, 30));

        Batch batch = new Batch();
        batch.setId(5L);
        batch.setCourse(course());
        batch.setAcademicYear(year);
        batch.setName("Batch 2026");
        batch.setSeatLimit(60);

        Section section = new Section();
        section.setId(4L);
        section.setName("A");
        section.setBatch(batch);
        section.setSeatLimit(60);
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
