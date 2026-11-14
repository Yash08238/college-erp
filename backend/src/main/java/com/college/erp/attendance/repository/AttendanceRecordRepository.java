package com.college.erp.attendance.repository;

import com.college.erp.attendance.domain.AttendanceRecord;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    long countByLectureSessionId(Long lectureSessionId);

    /**
     * Correction entry point: the row is read under a write lock so two concurrent corrections of
     * the same record cannot both believe they started from the same previous status.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AttendanceRecord r where r.id = :id")
    Optional<AttendanceRecord> findByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"student"})
    List<AttendanceRecord> findByLectureSessionId(Long lectureSessionId);

    @Override
    @EntityGraph(attributePaths = {"lectureSession", "lectureSession.subject",
            "lectureSession.faculty", "student"})
    Optional<AttendanceRecord> findById(Long id);

    /** Student history, newest first; the subject labels come along in the same query. */
    @Query("select r from AttendanceRecord r "
            + "join fetch r.lectureSession lecture "
            + "join fetch lecture.subject "
            + "where r.student.id = :studentId "
            + "order by lecture.sessionDate desc, lecture.startTime desc")
    Page<AttendanceRecord> findHistoryByStudentId(
            @Param("studentId") Long studentId, Pageable pageable);

    /**
     * Attendance aggregate per subject for one student. Native SQL because the "attended" bucket
     * is a filtered count, which keeps the calculation in one place instead of one query per status.
     */
    @Query(value = """
            select s.id                                   as subjectId,
                   s.code                                 as subjectCode,
                   s.name                                 as subjectName,
                   count(*)                               as total,
                   count(*) filter (where ar.status in ('PRESENT', 'LATE')) as attended
            from attendance_records ar
            join lecture_sessions ls on ls.id = ar.lecture_session_id
            join subjects s on s.id = ls.subject_id
            where ar.student_id = :studentId
            group by s.id, s.code, s.name
            order by s.code
            """, nativeQuery = true)
    List<SubjectAttendanceRow> summariseBySubject(@Param("studentId") Long studentId);
}
