package com.college.erp.exam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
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
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.config.ExamGradingProperties;
import com.college.erp.config.ExamGradingProperties.GradeBand;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.domain.ExamResult;
import com.college.erp.exam.domain.ExamResultCorrection;
import com.college.erp.exam.domain.ExamResultStatus;
import com.college.erp.exam.dto.ExamResultCorrectionRequest;
import com.college.erp.exam.dto.MarkItemRequest;
import com.college.erp.exam.dto.MarksEntryRequest;
import com.college.erp.exam.repository.ExamResultCorrectionRepository;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.exam.service.ExamGrading;
import com.college.erp.exam.service.ExamResultService;
import com.college.erp.exam.service.ExamService;
import com.college.erp.exam.service.ResultNotifier;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExamResultServiceTest {

    private static final Long FACULTY_ID = 7L;
    private static final Long EXAM_ID = 21L;

    @Mock
    private ExamService examService;

    @Mock
    private ExamResultRepository examResultRepository;

    @Mock
    private ExamResultCorrectionRepository examResultCorrectionRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private AuditRecorder auditRecorder;

    @Mock
    private ResultNotifier resultNotifier;

    private ExamResultService examResultService;

    private Exam exam;
    private UserAccount faculty;
    private Student first;
    private Student second;

    @BeforeEach
    void setUp() {
        examResultService = new ExamResultService(
                examService,
                examResultRepository,
                examResultCorrectionRepository,
                enrollmentRepository,
                userAccountRepository,
                auditRecorder,
                grading(),
                resultNotifier);

        exam = exam();
        faculty = account(FACULTY_ID, RoleCode.FACULTY, "Faculty Seven");
        first = student(11L, "STU-1", "Aarav Sharma");
        second = student(12L, "STU-2", "Bhavna Rao");
    }

    @Test
    void enterRejectsAMissingStudent() {
        stubEntryPreconditions();
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first), enrollment(second)));

        assertThatThrownBy(() -> examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(new MarkItemRequest(11L, false,
                        new BigDecimal("40")))),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("missing")
                .hasMessageContaining("STU-2");
        verify(examResultRepository, never()).saveAll(anyList());
    }

    @Test
    void enterRejectsADuplicateStudent() {
        stubEntryPreconditions();
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first)));

        assertThatThrownBy(() -> examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(
                        new MarkItemRequest(11L, false, new BigDecimal("40")),
                        new MarkItemRequest(11L, false, new BigDecimal("41")))),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("more than once");
        verify(examResultRepository, never()).saveAll(anyList());
    }

    @Test
    void enterRejectsMarksAboveTheMaximum() {
        stubEntryPreconditions();
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first)));

        assertThatThrownBy(() -> examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(new MarkItemRequest(11L, false,
                        new BigDecimal("50.01")))),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("exceed the maximum");
        verify(examResultRepository, never()).saveAll(anyList());
    }

    @Test
    void enterRejectsAnAbsentStudentThatAlsoCarriesMarks() {
        stubEntryPreconditions();
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first)));

        assertThatThrownBy(() -> examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(new MarkItemRequest(11L, true,
                        new BigDecimal("40")))),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("absent");
        verify(examResultRepository, never()).saveAll(anyList());
    }

    @Test
    void enterRejectsASecondEntry() {
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam);
        when(examResultRepository.countByExamId(EXAM_ID)).thenReturn(2L);

        assertThatThrownBy(() -> examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(new MarkItemRequest(11L, false,
                        new BigDecimal("40")))),
                principal()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already entered");
        verify(examResultRepository, never()).saveAll(anyList());
    }

    @Test
    void enterStoresTheScaleGradeTheStatusAndAudits() {
        stubEntryPreconditions();
        when(userAccountRepository.findById(FACULTY_ID)).thenReturn(Optional.of(faculty));
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first), enrollment(second)));

        examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(
                        new MarkItemRequest(11L, false, new BigDecimal("45")),
                        new MarkItemRequest(12L, true, null))),
                principal());

        ArgumentCaptor<List<ExamResult>> captor = ArgumentCaptor.forClass(List.class);
        verify(examResultRepository).saveAll(captor.capture());
        List<ExamResult> saved = captor.getValue();
        assertThat(saved).hasSize(2);

        ExamResult graded = saved.get(0);
        assertThat(graded.getMarksObtained()).isEqualByComparingTo("45.00");
        assertThat(graded.getGrade()).isEqualTo("O");
        assertThat(graded.getGradePoints()).isEqualByComparingTo("10.00");
        assertThat(graded.getStatus()).isEqualTo(ExamResultStatus.PASS);
        assertThat(graded.isAbsent()).isFalse();

        ExamResult absent = saved.get(1);
        assertThat(absent.getMarksObtained()).isNull();
        assertThat(absent.getGrade()).isEqualTo("F");
        assertThat(absent.getGradePoints()).isEqualByComparingTo("0.00");
        assertThat(absent.getStatus()).isEqualTo(ExamResultStatus.FAIL);
        assertThat(absent.isAbsent()).isTrue();

        verify(auditRecorder).record(
                eq(FACULTY_ID), eq("EXAM_MARKS_ENTERED"), eq("EXAM"), eq(EXAM_ID),
                contains("pass=1"));
    }

    @Test
    void enterRejectsAFacultyMemberWhoIsNotAllocated() {
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam);
        doThrow(new ForbiddenOperationException("Only the faculty member allocated to CS101"))
                .when(examService).requireAllocatedFaculty(any(), any());

        assertThatThrownBy(() -> examResultService.enter(
                EXAM_ID,
                new MarksEntryRequest(List.of(new MarkItemRequest(11L, false,
                        new BigDecimal("40")))),
                principal()))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("allocated");
        verify(enrollmentRepository, never())
                .findWithStudentsBySectionAndStatus(any(), any());
    }

    @Test
    void correctRequiresAReason() {
        when(examResultRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(result(55L, new BigDecimal("45.00"), false)));

        assertThatThrownBy(() -> examResultService.correct(
                EXAM_ID, 55L,
                new ExamResultCorrectionRequest(false, new BigDecimal("46"), "   "),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("reason");
        verify(examResultCorrectionRepository, never()).save(any());
    }

    @Test
    void correctRejectsAnUnchangedValue() {
        when(examResultRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(result(55L, new BigDecimal("45.00"), false)));

        assertThatThrownBy(() -> examResultService.correct(
                EXAM_ID, 55L,
                new ExamResultCorrectionRequest(false, new BigDecimal("45.00"), "Typo"),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("same as the current");
        verify(examResultCorrectionRepository, never()).save(any());
    }

    @Test
    void correctWritesTheHistoryRowAndNotifiesTheStudent() {
        ExamResult result = result(55L, new BigDecimal("45.00"), false);
        when(examResultRepository.findByIdForUpdate(55L)).thenReturn(Optional.of(result));
        when(userAccountRepository.findById(FACULTY_ID)).thenReturn(Optional.of(faculty));

        examResultService.correct(
                EXAM_ID, 55L,
                new ExamResultCorrectionRequest(false, new BigDecimal("30"), "Answer key fix"),
                principal());

        ArgumentCaptor<ExamResultCorrection> captor =
                ArgumentCaptor.forClass(ExamResultCorrection.class);
        verify(examResultCorrectionRepository).save(captor.capture());
        ExamResultCorrection correction = captor.getValue();
        assertThat(correction.getPreviousMarks()).isEqualByComparingTo("45.00");
        assertThat(correction.getNewMarks()).isEqualByComparingTo("30.00");
        assertThat(correction.getPreviousGrade()).isEqualTo("O");
        assertThat(correction.getNewGrade()).isEqualTo("B+");
        assertThat(correction.getPreviousStatus()).isEqualTo(ExamResultStatus.PASS);
        assertThat(correction.getNewStatus()).isEqualTo(ExamResultStatus.PASS);
        assertThat(correction.getReason()).isEqualTo("Answer key fix");
        assertThat(correction.getCorrectedBy().getId()).isEqualTo(FACULTY_ID);

        assertThat(result.getMarksObtained()).isEqualByComparingTo("30.00");
        assertThat(result.getGrade()).isEqualTo("B+");
        assertThat(result.getStatus()).isEqualTo(ExamResultStatus.PASS);
        verify(resultNotifier).resultCorrected(
                eq(exam), eq(first), any(), any(), eq(false), eq("Answer key fix"));
        verify(auditRecorder).record(
                eq(FACULTY_ID), eq("EXAM_RESULT_CORRECTED"), eq("EXAM_RESULT"), eq(55L),
                contains("Answer key fix"));
    }

    @Test
    void correctRejectsMarksAboveTheMaximum() {
        when(examResultRepository.findByIdForUpdate(55L))
                .thenReturn(Optional.of(result(55L, new BigDecimal("45.00"), false)));

        assertThatThrownBy(() -> examResultService.correct(
                EXAM_ID, 55L,
                new ExamResultCorrectionRequest(false, new BigDecimal("60"), "Too generous"),
                principal()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("exceed the maximum");
        verify(examResultCorrectionRepository, never()).save(any());
    }

    private void stubEntryPreconditions() {
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam);
    }

    private ExamResult result(Long id, BigDecimal marks, boolean absent) {
        ExamResult result = new ExamResult();
        result.setId(id);
        result.setExam(exam);
        result.setStudent(first);
        result.setMarksObtained(marks);
        result.setAbsent(absent);
        result.setGrade("O");
        result.setGradePoints(new BigDecimal("10.00"));
        result.setStatus(ExamResultStatus.PASS);
        result.setEnteredBy(faculty);
        result.setEnteredAt(Instant.parse("2026-11-16T10:00:00Z"));
        return result;
    }

    private Exam exam() {
        AcademicYear year = new AcademicYear();
        year.setId(9L);
        year.setCode("2026-2027");
        year.setStartDate(LocalDate.of(2026, 7, 1));
        year.setEndDate(LocalDate.of(2027, 6, 30));

        Course course = new Course();
        course.setId(1L);
        course.setCode("BTECH");
        course.setName("B.Tech");
        course.setSemesterCount(8);

        Batch batch = new Batch();
        batch.setId(5L);
        batch.setCourse(course);
        batch.setAcademicYear(year);
        batch.setName("Batch 2026");
        batch.setSeatLimit(60);

        Subject subject = new Subject();
        subject.setId(3L);
        subject.setCode("CS101");
        subject.setName("Data Structures");
        subject.setCourse(course);
        subject.setCredits(4);
        subject.setSemesterNumber(1);

        Section section = new Section();
        section.setId(4L);
        section.setName("A");
        section.setBatch(batch);
        section.setSeatLimit(60);

        Exam exam = new Exam();
        exam.setId(EXAM_ID);
        exam.setSubject(subject);
        exam.setSection(section);
        exam.setName("Mid term");
        exam.setMaxMarks(new BigDecimal("50.00"));
        exam.setPassMarks(new BigDecimal("20.00"));
        return exam;
    }

    private static Student student(Long id, String enrollmentNumber, String fullName) {
        Student student = new Student();
        student.setId(id);
        student.setEnrollmentNumber(enrollmentNumber);
        student.setFullName(fullName);
        return student;
    }

    private static Enrollment enrollment(Student student) {
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        return enrollment;
    }

    private static UserAccount account(Long id, RoleCode roleCode, String fullName) {
        Role role = new Role();
        role.setCode(roleCode.name());
        role.setName(roleCode.displayName());

        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername("user" + id);
        account.setEmail("user" + id + "@test.local");
        account.setFullName(fullName);
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    private AppUserDetails principal() {
        return AppUserDetails.from(faculty);
    }

    private static ExamGrading grading() {
        return new ExamGrading(new ExamGradingProperties(List.of(
                new GradeBand(new BigDecimal("90"), "O", new BigDecimal("10")),
                new GradeBand(new BigDecimal("80"), "A+", new BigDecimal("9")),
                new GradeBand(new BigDecimal("70"), "A", new BigDecimal("8")),
                new GradeBand(new BigDecimal("60"), "B+", new BigDecimal("7")),
                new GradeBand(new BigDecimal("50"), "B", new BigDecimal("6")),
                new GradeBand(new BigDecimal("40"), "C", new BigDecimal("5")),
                new GradeBand(new BigDecimal("0"), "F", new BigDecimal("0")))));
    }
}
