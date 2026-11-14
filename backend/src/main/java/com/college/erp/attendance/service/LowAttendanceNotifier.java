package com.college.erp.attendance.service;

import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.attendance.dto.AttendanceSummaryResponse;
import com.college.erp.attendance.dto.SubjectAttendanceResponse;
import com.college.erp.attendance.repository.NotificationDao;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.LinkedHashSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns a low-attendance percentage into an in-app notification.
 *
 * <p>Runs in the caller's transaction so a marking that fails to save cannot leave a flag behind.
 * The dedupe key plus the partial unique index guarantee at most one unread flag per student and
 * subject, even when two corrections race.
 */
@Service
public class LowAttendanceNotifier {

    private static final int MAX_TITLE = 120;
    private static final int MAX_MESSAGE = 500;

    private final AttendanceSummaryService attendanceSummaryService;
    private final StudentRepository studentRepository;
    private final NotificationDao notificationDao;

    public LowAttendanceNotifier(
            AttendanceSummaryService attendanceSummaryService,
            StudentRepository studentRepository,
            NotificationDao notificationDao) {
        this.attendanceSummaryService = attendanceSummaryService;
        this.studentRepository = studentRepository;
        this.notificationDao = notificationDao;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public int refresh(Collection<Long> studentIds) {
        int inserted = 0;
        for (Long studentId : new LinkedHashSet<>(studentIds)) {
            Student student = studentRepository.findById(studentId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Student " + studentId + " disappeared while flagging attendance."));
            AttendanceSummaryResponse summary = attendanceSummaryService.summarise(student);
            for (SubjectAttendanceResponse subject : summary.subjects()) {
                if (!subject.belowThreshold()) {
                    continue;
                }
                inserted += notificationDao.insertLowAttendanceFlag(
                        student.getUser().getId(),
                        title(subject),
                        message(summary, subject),
                        dedupeKey(subject));
            }
        }
        return inserted;
    }

    public static String dedupeKey(SubjectAttendanceResponse subject) {
        return "LOW_ATTENDANCE:SUBJECT:" + subject.subjectId();
    }

    private static String title(SubjectAttendanceResponse subject) {
        return clamp("Low attendance in " + subject.subjectCode(), MAX_TITLE);
    }

    private static String message(
            AttendanceSummaryResponse summary, SubjectAttendanceResponse subject) {
        BigDecimal threshold = summary.thresholdPercent();
        return clamp(
                "Your attendance in " + subject.subjectCode() + " - " + subject.subjectName()
                        + " is " + subject.percentage() + "%, below the required " + threshold
                        + "%. Attend the next sessions to recover.",
                MAX_MESSAGE);
    }

    private static String clamp(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
