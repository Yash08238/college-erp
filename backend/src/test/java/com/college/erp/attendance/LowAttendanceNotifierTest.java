package com.college.erp.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.attendance.dto.AttendanceSummaryResponse;
import com.college.erp.attendance.dto.SubjectAttendanceResponse;
import com.college.erp.attendance.repository.NotificationDao;
import com.college.erp.attendance.service.AttendanceSummaryService;
import com.college.erp.attendance.service.LowAttendanceNotifier;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class LowAttendanceNotifierTest {

    @Mock
    private AttendanceSummaryService attendanceSummaryService;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private NotificationDao notificationDao;

    private LowAttendanceNotifier notifier;

    @BeforeEach
    void setUp() {
        notifier = new LowAttendanceNotifier(
                attendanceSummaryService, studentRepository, notificationDao);
    }

    @Test
    void refreshFlagsOnlySubjectsBelowTheThreshold() {
        Student student = student();
        when(studentRepository.findById(5L)).thenReturn(Optional.of(student));
        when(attendanceSummaryService.summarise(student))
                .thenReturn(summary(List.of(
                        subject(3L, "CS101", "Data Structures", "60.00", true),
                        subject(4L, "MA101", "Mathematics", "100.00", false))));
        when(notificationDao.insertLowAttendanceFlag(
                eq(11L), anyString(), anyString(), anyString())).thenReturn(1);

        int inserted = notifier.refresh(List.of(5L));

        assertThat(inserted).isEqualTo(1);
        ArgumentCaptor<String> title = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(notificationDao).insertLowAttendanceFlag(
                eq(11L), title.capture(), message.capture(), key.capture());
        assertThat(title.getValue()).isEqualTo("Low attendance in CS101");
        assertThat(message.getValue()).contains("60.00%").contains("75.00%");
        assertThat(key.getValue()).isEqualTo("LOW_ATTENDANCE:SUBJECT:3");
    }

    @Test
    void refreshProcessesADuplicatedStudentOnlyOnce() {
        Student student = student();
        when(studentRepository.findById(5L)).thenReturn(Optional.of(student));
        when(attendanceSummaryService.summarise(student)).thenReturn(summary(List.of()));

        int inserted = notifier.refresh(List.of(5L, 5L));

        assertThat(inserted).isZero();
        verify(attendanceSummaryService, times(1)).summarise(student);
        verify(notificationDao, never())
                .insertLowAttendanceFlag(any(), any(), any(), any());
    }

    @Test
    void refreshClampsTheMessageToTheColumnSize() {
        Student student = student();
        String longName = "X".repeat(600);
        when(studentRepository.findById(5L)).thenReturn(Optional.of(student));
        when(attendanceSummaryService.summarise(student))
                .thenReturn(summary(List.of(
                        subject(3L, "CS101", longName, "10.00", true))));

        notifier.refresh(List.of(5L));

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(notificationDao).insertLowAttendanceFlag(
                eq(11L), anyString(), message.capture(), anyString());
        assertThat(message.getValue()).hasSize(500);
    }

    @Test
    void refreshFailsLoudlyWhenTheStudentDisappeared() {
        when(studentRepository.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> notifier.refresh(List.of(5L)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Student 5");
    }

    private static AttendanceSummaryResponse summary(List<SubjectAttendanceResponse> subjects) {
        return new AttendanceSummaryResponse(
                5L,
                "STU-2026-000005",
                "Student Five",
                new BigDecimal("75.00"),
                10,
                5,
                new BigDecimal("50.00"),
                true,
                subjects);
    }

    private static SubjectAttendanceResponse subject(
            Long id, String code, String name, String percentage, boolean belowThreshold) {
        return new SubjectAttendanceResponse(
                id, code, name, 5, 3, new BigDecimal(percentage), belowThreshold);
    }

    private static Student student() {
        Role role = new Role();
        role.setCode(RoleCode.STUDENT.name());
        role.setName(RoleCode.STUDENT.displayName());

        UserAccount account = new UserAccount();
        account.setId(11L);
        account.setUsername("student.five");
        account.setEmail("student.five@test.local");
        account.setFullName("Student Five");
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);

        Student student = new Student();
        student.setId(5L);
        student.setEnrollmentNumber("STU-2026-000005");
        student.setFullName("Student Five");
        student.setUser(account);
        return student;
    }
}
