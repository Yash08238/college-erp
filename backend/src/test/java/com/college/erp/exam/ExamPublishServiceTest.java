package com.college.erp.exam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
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
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.domain.ExamResult;
import com.college.erp.exam.dto.PublishExamResponse;
import com.college.erp.exam.repository.ExamRepository;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.exam.service.ExamPublishService;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ExamPublishServiceTest {

    private static final Long EXAM_ID = 21L;
    private static final Long ADMIN_ID = 1L;

    @Mock
    private ExamService examService;

    @Mock
    private ExamRepository examRepository;

    @Mock
    private ExamResultRepository examResultRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private AuditRecorder auditRecorder;

    @Mock
    private ResultNotifier resultNotifier;

    private ExamPublishService publishService;
    private UserAccount admin;

    @BeforeEach
    void setUp() {
        publishService = new ExamPublishService(
                examService,
                examRepository,
                examResultRepository,
                enrollmentRepository,
                userAccountRepository,
                auditRecorder,
                resultNotifier);
        admin = account(ADMIN_ID, RoleCode.SUPER_ADMIN, "Super Admin");
    }

    @Test
    void publishingTwiceIsRejected() {
        Exam exam = exam();
        exam.setPublishedAt(Instant.parse("2026-11-16T10:00:00Z"));
        exam.setPublishedBy(admin);
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam);

        assertThatThrownBy(() -> publishService.publish(EXAM_ID, principal()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already published");
        verify(examRepository, never()).save(any());
        verify(resultNotifier, never()).resultsPublished(any(), anyList());
    }

    @Test
    void publishingIsRefusedWhileAStudentHasNoMarks() {
        Exam exam = exam();
        Student first = student(11L, "STU-1");
        Student second = student(12L, "STU-2");
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam);
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first), enrollment(second)));
        when(examResultRepository.findWithStudentsByExamId(EXAM_ID))
                .thenReturn(List.of(result(exam, first)));

        assertThatThrownBy(() -> publishService.publish(EXAM_ID, principal()))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("STU-2")
                .hasMessageContaining("1 active student");
        verify(examRepository, never()).save(any());
    }

    @Test
    void publishingFlipsTheStateAuditsAndNotifiesEveryStudent() {
        Exam exam = exam();
        Student first = student(11L, "STU-1");
        Student second = student(12L, "STU-2");
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam);
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of(enrollment(first), enrollment(second)));
        when(examResultRepository.findWithStudentsByExamId(EXAM_ID))
                .thenReturn(List.of(result(exam, first), result(exam, second)));
        when(userAccountRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin));
        when(resultNotifier.resultsPublished(eq(exam), anyList())).thenReturn(2);

        PublishExamResponse response = publishService.publish(EXAM_ID, principal());

        assertThat(exam.isPublished()).isTrue();
        assertThat(exam.getPublishedBy().getId()).isEqualTo(ADMIN_ID);
        assertThat(response.resultsPublished()).isEqualTo(2);
        assertThat(response.studentsNotified()).isEqualTo(2);
        assertThat(response.exam().published()).isTrue();
        verify(examRepository).save(exam);
        verify(auditRecorder).record(
                eq(ADMIN_ID), eq("EXAM_PUBLISHED"), eq("EXAM"), eq(EXAM_ID),
                contains("Published 2 results"));
    }

    @Test
    void publishingIsRefusedWhenTheSectionHasNoActiveStudents() {
        when(examService.lockForWrite(EXAM_ID)).thenReturn(exam());
        when(enrollmentRepository.findWithStudentsBySectionAndStatus(4L, EnrollmentStatus.ACTIVE))
                .thenReturn(List.of());

        assertThatThrownBy(() -> publishService.publish(EXAM_ID, principal()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no active students");
        verify(resultNotifier, never()).resultsPublished(any(), anyList());
    }

    private ExamResult result(Exam exam, Student student) {
        ExamResult result = new ExamResult();
        result.setExam(exam);
        result.setStudent(student);
        result.setMarksObtained(new BigDecimal("45.00"));
        result.setGrade("O");
        result.setGradePoints(new BigDecimal("10.00"));
        result.setEnteredBy(admin);
        result.setEnteredAt(Instant.parse("2026-11-16T10:00:00Z"));
        return result;
    }

    private static Exam exam() {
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

    private static Student student(Long id, String enrollmentNumber) {
        Student student = new Student();
        student.setId(id);
        student.setEnrollmentNumber(enrollmentNumber);
        student.setFullName("Student " + id);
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
        return AppUserDetails.from(admin);
    }
}
