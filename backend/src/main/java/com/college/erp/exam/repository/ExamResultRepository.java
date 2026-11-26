package com.college.erp.exam.repository;

import com.college.erp.exam.domain.ExamResult;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamResultRepository extends JpaRepository<ExamResult, Long> {

    /**
     * Row lock for corrections: two corrections of the same result must not both start from the
     * same previous value, or the history would describe a transition that never happened.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ExamResult r where r.id = :id")
    Optional<ExamResult> findByIdForUpdate(@Param("id") Long id);

    long countByExamId(Long examId);

    @Query("select r from ExamResult r "
            + "join fetch r.student student "
            + "join fetch r.enteredBy "
            + "where r.exam.id = :examId "
            + "order by student.fullName asc, student.enrollmentNumber asc")
    List<ExamResult> findWithStudentsByExamId(@Param("examId") Long examId);

    /**
     * Report card source: published results only, with the subject already fetched for grouping and
     * credits. The publication filter lives in the query so no caller can forget it.
     */
    @Query("select r from ExamResult r "
            + "join fetch r.exam exam "
            + "join fetch exam.subject subject "
            + "where r.student.id = :studentId and exam.publishedAt is not null "
            + "order by subject.semesterNumber asc, subject.code asc")
    List<ExamResult> findPublishedByStudentId(@Param("studentId") Long studentId);

    @Query("select r.exam.id as examId, count(r) as total from ExamResult r "
            + "where r.exam.id in :examIds group by r.exam.id")
    List<ExamResultCount> countByExamIds(@Param("examIds") Collection<Long> examIds);
}
