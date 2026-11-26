package com.college.erp.exam.repository;

import com.college.erp.exam.domain.ExamResultCorrection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamResultCorrectionRepository
        extends JpaRepository<ExamResultCorrection, Long> {

    @Query("select c from ExamResultCorrection c "
            + "join fetch c.correctedBy actor "
            + "join fetch c.examResult result "
            + "join fetch result.student student "
            + "where result.id = :resultId "
            + "order by c.correctedAt desc")
    List<ExamResultCorrection> findWithActorByResultId(@Param("resultId") Long resultId);

    @Query("select c from ExamResultCorrection c "
            + "join fetch c.correctedBy actor "
            + "join fetch c.examResult result "
            + "join fetch result.student student "
            + "where result.exam.id = :examId "
            + "order by c.correctedAt desc")
    List<ExamResultCorrection> findWithActorByExamId(@Param("examId") Long examId);
}
