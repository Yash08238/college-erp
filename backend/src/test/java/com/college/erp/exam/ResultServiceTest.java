package com.college.erp.exam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Subject;
import com.college.erp.admission.domain.Student;
import com.college.erp.attendance.service.StudentContext;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.domain.ExamResult;
import com.college.erp.exam.domain.ExamResultStatus;
import com.college.erp.exam.dto.MyResultsResponse;
import com.college.erp.exam.dto.SemesterResultResponse;
import com.college.erp.exam.dto.SubjectResultResponse;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.exam.service.ResultService;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ResultServiceTest {

    private static final Long STUDENT_ID = 11L;
    private static final Long STUDENT_USER_ID = 8L;

    @Mock
    private StudentContext studentContext;

    @Mock
    private ExamResultRepository examResultRepository;

    private ResultService resultService;
    private Student student;

    @BeforeEach
    void setUp() {
        resultService = new ResultService(studentContext, examResultRepository);
        student = new Student();
        student.setId(STUDENT_ID);
        student.setEnrollmentNumber("STU-1");
        student.setFullName("Aarav Sharma");
        when(studentContext.requireByUserId(STUDENT_USER_ID)).thenReturn(student);
    }

    @Test
    void theGpaIsWeightedBySubjectCredits() {
        when(examResultRepository.findPublishedByStudentId(STUDENT_ID)).thenReturn(List.of(
                result(1, "CS101", 4, "10.00", ExamResultStatus.PASS, "45.00", false),
                result(1, "CS102", 2, "8.00", ExamResultStatus.PASS, "35.00", false)));

        MyResultsResponse response = resultService.myResults(principal());

        assertThat(response.semesters()).hasSize(1);
        SemesterResultResponse semester = response.semesters().get(0);
        assertThat(semester.semesterNumber()).isEqualTo(1);
        assertThat(semester.creditsTotal()).isEqualTo(6);
        assertThat(semester.creditsEarned()).isEqualTo(6);
        assertThat(semester.gpa()).isEqualByComparingTo("9.33");
        verify(examResultRepository).findPublishedByStudentId(STUDENT_ID);
    }

    @Test
    void anAbsenceCountsInTheDenominatorAtZeroPoints() {
        when(examResultRepository.findPublishedByStudentId(STUDENT_ID)).thenReturn(List.of(
                result(1, "CS101", 4, "0.00", ExamResultStatus.FAIL, null, true),
                result(1, "CS102", 4, "8.00", ExamResultStatus.PASS, "35.00", false)));

        SemesterResultResponse semester = resultService.myResults(principal()).semesters().get(0);

        assertThat(semester.creditsTotal()).isEqualTo(8);
        assertThat(semester.creditsEarned()).isEqualTo(4);
        assertThat(semester.gpa()).isEqualByComparingTo("4.00");
        SubjectResultResponse absent = semester.subjects().get(0);
        assertThat(absent.absent()).isTrue();
        assertThat(absent.marksObtained()).isNull();
        assertThat(absent.percentage()).isNull();
        assertThat(absent.grade()).isEqualTo("F");
    }

    @Test
    void aSemesterWithoutCreditsReportsZeroInsteadOfDividingByZero() {
        when(examResultRepository.findPublishedByStudentId(STUDENT_ID)).thenReturn(List.of(
                result(2, "CS201", 0, "9.00", ExamResultStatus.PASS, "30.00", false)));

        SemesterResultResponse semester = resultService.myResults(principal()).semesters().get(0);

        assertThat(semester.creditsTotal()).isZero();
        assertThat(semester.gpa()).isEqualByComparingTo("0.00");
    }

    @Test
    void semestersAreGroupedAndOrderedByNumber() {
        when(examResultRepository.findPublishedByStudentId(STUDENT_ID)).thenReturn(List.of(
                result(2, "CS201", 3, "9.00", ExamResultStatus.PASS, "30.00", false),
                result(1, "CS101", 4, "8.00", ExamResultStatus.PASS, "40.00", false)));

        MyResultsResponse response = resultService.myResults(principal());

        assertThat(response.semesters()).extracting(SemesterResultResponse::semesterNumber)
                .containsExactly(1, 2);
        assertThat(response.semesters().get(0).subjects()).extracting(
                SubjectResultResponse::subjectCode).containsExactly("CS101");
    }

    @Test
    void aStudentWithNothingPublishedSeesAnEmptyCard() {
        when(examResultRepository.findPublishedByStudentId(STUDENT_ID)).thenReturn(List.of());

        MyResultsResponse response = resultService.myResults(principal());

        assertThat(response.enrollmentNumber()).isEqualTo("STU-1");
        assertThat(response.fullName()).isEqualTo("Aarav Sharma");
        assertThat(response.semesters()).isEmpty();
    }

    private static ExamResult result(
            int semesterNumber,
            String subjectCode,
            int credits,
            String gradePoints,
            ExamResultStatus status,
            String marks,
            boolean absent) {
        Course course = new Course();
        course.setId(1L);
        course.setCode("BTECH");

        Subject subject = new Subject();
        subject.setId((long) subjectCode.hashCode());
        subject.setCode(subjectCode);
        subject.setName("Subject " + subjectCode);
        subject.setCourse(course);
        subject.setCredits(credits);
        subject.setSemesterNumber(semesterNumber);

        Exam exam = new Exam();
        exam.setId((long) subjectCode.hashCode());
        exam.setSubject(subject);
        exam.setName("Mid term");
        exam.setMaxMarks(new BigDecimal("50.00"));
        exam.setPassMarks(new BigDecimal("20.00"));

        ExamResult result = new ExamResult();
        result.setExam(exam);
        result.setMarksObtained(marks == null ? null : new BigDecimal(marks));
        result.setAbsent(absent);
        result.setGrade(absent ? "F" : "A");
        result.setGradePoints(new BigDecimal(gradePoints));
        result.setStatus(status);
        result.setEnteredAt(Instant.parse("2026-11-16T10:00:00Z"));
        return result;
    }

    private static AppUserDetails principal() {
        Role role = new Role();
        role.setCode(RoleCode.STUDENT.name());
        role.setName(RoleCode.STUDENT.displayName());

        UserAccount account = new UserAccount();
        account.setId(STUDENT_USER_ID);
        account.setUsername("student8");
        account.setEmail("student8@test.local");
        account.setFullName("Aarav Sharma");
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return AppUserDetails.from(account);
    }
}
