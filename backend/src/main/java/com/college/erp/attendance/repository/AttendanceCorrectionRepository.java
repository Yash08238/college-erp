package com.college.erp.attendance.repository;

import com.college.erp.attendance.domain.AttendanceCorrection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceCorrectionRepository
        extends JpaRepository<AttendanceCorrection, Long> {

    List<AttendanceCorrection> findByAttendanceRecordIdOrderByCorrectedAtDesc(
            Long attendanceRecordId);

    long countByAttendanceRecordId(Long attendanceRecordId);
}
