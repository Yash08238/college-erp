package com.college.erp.attendance.service;

import com.college.erp.admission.domain.Student;
import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.dto.AttendanceSummaryResponse;
import com.college.erp.attendance.dto.SessionAttendanceResponse;
import com.college.erp.attendance.dto.SubjectAttendanceResponse;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.attendance.repository.SubjectAttendanceRow;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.query.PageRequests;
import com.college.erp.config.AttendanceProperties;
import com.college.erp.security.AppUserDetails;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Attendance percentages for one student.
 *
 * <p>This is the only place that turns counts into a percentage and decides "below threshold", so
 * the report the student sees and the notification the notifier writes cannot disagree.
 * PRESENT and LATE count as attended; a student with no recorded sessions is not flagged.
 */
@Service
@Transactional(readOnly = true)
public class AttendanceSummaryService {

    private final AttendanceRecordRepository attendanceRecordRepository;
    private final StudentContext studentContext;
    private final AttendanceProperties attendanceProperties;

    public AttendanceSummaryService(
            AttendanceRecordRepository attendanceRecordRepository,
            StudentContext studentContext,
            AttendanceProperties attendanceProperties) {
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.studentContext = studentContext;
        this.attendanceProperties = attendanceProperties;
    }

    public AttendanceSummaryResponse currentStudent(AppUserDetails principal) {
        return summarise(studentContext.requireByUserId(principal.getId()));
    }

    public AttendanceSummaryResponse summarise(Student student) {
        BigDecimal threshold = attendanceProperties.thresholdPercent();
        List<SubjectAttendanceResponse> subjects =
                attendanceRecordRepository.summariseBySubject(student.getId()).stream()
                        .map(row -> toSubject(row, threshold))
                        .toList();

        long totalSessions = subjects.stream().mapToLong(SubjectAttendanceResponse::total).sum();
        long attendedSessions = subjects.stream().mapToLong(SubjectAttendanceResponse::attended).sum();
        BigDecimal percentage = percentage(attendedSessions, totalSessions);
        return new AttendanceSummaryResponse(
                student.getId(),
                student.getEnrollmentNumber(),
                student.getFullName(),
                threshold,
                totalSessions,
                attendedSessions,
                percentage,
                isBelow(percentage, totalSessions, threshold),
                subjects);
    }

    public PageResponse<SessionAttendanceResponse> currentStudentSessions(
            AppUserDetails principal, int page, int size) {
        Student student = studentContext.requireByUserId(principal.getId());
        Pageable pageable = PageRequests.of(page, size, Sort.unsorted());
        Page<AttendanceRecord> result =
                attendanceRecordRepository.findHistoryByStudentId(student.getId(), pageable);
        return PageResponse.from(result, SessionAttendanceResponse::from);
    }

    public static BigDecimal percentage(long attended, long total) {
        if (total <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        }
        return BigDecimal.valueOf(attended)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }

    public static boolean isBelow(BigDecimal percentage, long total, BigDecimal threshold) {
        return total > 0 && percentage.compareTo(threshold) < 0;
    }

    private static SubjectAttendanceResponse toSubject(
            SubjectAttendanceRow row, BigDecimal threshold) {
        BigDecimal percentage = percentage(row.getAttended(), row.getTotal());
        return new SubjectAttendanceResponse(
                row.getSubjectId(),
                row.getSubjectCode(),
                row.getSubjectName(),
                row.getTotal(),
                row.getAttended(),
                percentage,
                isBelow(percentage, row.getTotal(), threshold));
    }
}
