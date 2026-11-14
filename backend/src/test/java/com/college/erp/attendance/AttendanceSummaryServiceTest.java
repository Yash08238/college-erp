package com.college.erp.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.college.erp.admission.domain.Student;
import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.domain.AttendanceStatus;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.academic.domain.Subject;
import com.college.erp.attendance.dto.AttendanceSummaryResponse;
import com.college.erp.attendance.dto.SessionAttendanceResponse;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.attendance.repository.SubjectAttendanceRow;
import com.college.erp.attendance.service.AttendanceSummaryService;
import com.college.erp.attendance.service.StudentContext;
import com.college.erp.common.api.PageResponse;
import com.college.erp.config.AttendanceProperties;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class AttendanceSummaryServiceTest {

    @Mock
    private AttendanceRecordRepository attendanceRecordRepository;

    @Mock
    private StudentContext studentContext;

    private AttendanceSummaryService attendanceSummaryService;

    @BeforeEach
    void setUp() {
        attendanceSummaryService = new AttendanceSummaryService(
                attendanceRecordRepository,
                studentContext,
                new AttendanceProperties(new BigDecimal("75.00")));
    }

    @Test
    void percentageCountsPresentAndLateAsAttended() {
        assertThat(AttendanceSummaryService.percentage(4, 5))
                .isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(AttendanceSummaryService.percentage(2, 3))
                .isEqualByComparingTo(new BigDecimal("66.67"));
        assertThat(AttendanceSummaryService.percentage(0, 0))
                .isEqualByComparingTo(new BigDecimal("0.00"));
    }

    @Test
    void exactlyTheThresholdIsNotBelowIt() {
        assertThat(AttendanceSummaryService.isBelow(new BigDecimal("75.00"), 4, new BigDecimal("75.00")))
                .isFalse();
        assertThat(AttendanceSummaryService.isBelow(new BigDecimal("74.99"), 4, new BigDecimal("75.00")))
                .isTrue();
        assertThat(AttendanceSummaryService.isBelow(new BigDecimal("0.00"), 0, new BigDecimal("75.00")))
                .isFalse();
    }

    @Test
    void summariseAggregatesSubjectsAndFindsTheOverallPercentage() {
        Student student = student();
        when(attendanceRecordRepository.summariseBySubject(5L)).thenReturn(List.of(
                new Row(3L, "CS101", "Data Structures", 5, 3),
                new Row(4L, "MA101", "Mathematics", 5, 5)));

        AttendanceSummaryResponse summary = attendanceSummaryService.summarise(student);

        assertThat(summary.studentId()).isEqualTo(5L);
        assertThat(summary.thresholdPercent()).isEqualByComparingTo(new BigDecimal("75.00"));
        assertThat(summary.totalSessions()).isEqualTo(10);
        assertThat(summary.attendedSessions()).isEqualTo(8);
        assertThat(summary.percentage()).isEqualByComparingTo(new BigDecimal("80.00"));
        assertThat(summary.belowThreshold()).isFalse();
        assertThat(summary.subjects()).hasSize(2);
        assertThat(summary.subjects().get(0).percentage())
                .isEqualByComparingTo(new BigDecimal("60.00"));
        assertThat(summary.subjects().get(0).belowThreshold()).isTrue();
        assertThat(summary.subjects().get(1).belowThreshold()).isFalse();
    }

    @Test
    void aStudentWithoutSessionsIsNotFlagged() {
        when(attendanceRecordRepository.summariseBySubject(5L)).thenReturn(List.of());

        AttendanceSummaryResponse summary = attendanceSummaryService.summarise(student());

        assertThat(summary.totalSessions()).isZero();
        assertThat(summary.percentage()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.belowThreshold()).isFalse();
        assertThat(summary.subjects()).isEmpty();
    }

    @Test
    void currentStudentResolvesTheProfileFromThePrincipal() {
        AppUserDetails principal = principal();
        Student student = student();
        when(studentContext.requireByUserId(8L)).thenReturn(student);
        when(attendanceRecordRepository.summariseBySubject(5L)).thenReturn(List.of());

        AttendanceSummaryResponse summary = attendanceSummaryService.currentStudent(principal);

        assertThat(summary.fullName()).isEqualTo("Student Five");
    }

    @Test
    void sessionHistoryMapsTheLectureAndSubject() {
        AppUserDetails principal = principal();
        when(studentContext.requireByUserId(8L)).thenReturn(student());
        when(attendanceRecordRepository.findHistoryByStudentId(
                org.mockito.ArgumentMatchers.eq(5L), org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(record())));

        PageResponse<SessionAttendanceResponse> page =
                attendanceSummaryService.currentStudentSessions(principal, 0, 20);

        assertThat(page.content()).hasSize(1);
        SessionAttendanceResponse session = page.content().get(0);
        assertThat(session.subjectCode()).isEqualTo("CS101");
        assertThat(session.sessionDate()).isEqualTo(LocalDate.of(2026, 11, 9));
        assertThat(session.status()).isEqualTo(AttendanceStatus.PRESENT);
    }

    private static AttendanceRecord record() {
        Subject subject = new Subject();
        subject.setId(3L);
        subject.setCode("CS101");
        subject.setName("Data Structures");
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        subject.setActive(true);

        LectureSession lecture = new LectureSession();
        lecture.setId(100L);
        lecture.setSubject(subject);
        lecture.setSessionDate(LocalDate.of(2026, 11, 9));
        lecture.setStartTime(LocalTime.of(10, 0));
        lecture.setEndTime(LocalTime.of(11, 0));
        lecture.setRoom("Room 12");

        AttendanceRecord record = new AttendanceRecord();
        record.setId(200L);
        record.setLectureSession(lecture);
        record.setStudent(student());
        record.setStatus(AttendanceStatus.PRESENT);
        return record;
    }

    private static Student student() {
        Student student = new Student();
        student.setId(5L);
        student.setEnrollmentNumber("STU-2026-000005");
        student.setFullName("Student Five");
        student.setUser(account());
        return student;
    }

    private static AppUserDetails principal() {
        return AppUserDetails.from(account());
    }

    private static UserAccount account() {
        Role role = new Role();
        role.setCode(RoleCode.STUDENT.name());
        role.setName(RoleCode.STUDENT.displayName());

        UserAccount account = new UserAccount();
        account.setId(8L);
        account.setUsername("student.five");
        account.setEmail("student.five@test.local");
        account.setFullName("Student Five");
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    private record Row(Long subjectId, String subjectCode, String subjectName, long total,
            long attended) implements SubjectAttendanceRow {

        @Override
        public Long getSubjectId() {
            return subjectId;
        }

        @Override
        public String getSubjectCode() {
            return subjectCode;
        }

        @Override
        public String getSubjectName() {
            return subjectName;
        }

        @Override
        public long getTotal() {
            return total;
        }

        @Override
        public long getAttended() {
            return attended;
        }
    }
}
