package com.college.erp.exam.repository;

import com.college.erp.exam.domain.Exam;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExamRepository extends JpaRepository<Exam, Long>, JpaSpecificationExecutor<Exam> {

    boolean existsBySubjectIdAndSectionIdAndNameIgnoreCase(
            Long subjectId, Long sectionId, String name);

    /**
     * Locks the exam row for a write that must not interleave with another write, such as the
     * "marks are not entered yet" check or the "already published" check.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Exam e where e.id = :id")
    Optional<Exam> findByIdForUpdate(@Param("id") Long id);

    /** Labelled list rows: subject and section are needed for every row, never lazily per row. */
    @Override
    @EntityGraph(attributePaths = {
            "subject", "section", "section.batch", "section.batch.course", "section.batch.academicYear"
    })
    Page<Exam> findAll(Specification<Exam> specification, Pageable pageable);
}
