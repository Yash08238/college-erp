package com.college.erp.attendance.repository;

import com.college.erp.attendance.domain.LectureSession;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalTime;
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

public interface LectureSessionRepository
        extends JpaRepository<LectureSession, Long>, JpaSpecificationExecutor<LectureSession> {

    boolean existsBySectionIdAndSessionDateAndStartTime(
            Long sectionId, LocalDate sessionDate, LocalTime startTime);

    boolean existsByFacultyIdAndSessionDateAndStartTime(
            Long facultyUserId, LocalDate sessionDate, LocalTime startTime);

    /**
     * Row lock used by attendance marking: two concurrent markings of the same lecture serialise
     * here, so the loser's "already marked" check is real instead of a pre-check race.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LectureSession l where l.id = :id")
    Optional<LectureSession> findByIdForUpdate(@Param("id") Long id);

    /** List query with the labels the response needs, so rows cost one query. */
    @Override
    @EntityGraph(attributePaths = {"subject", "section", "section.batch", "faculty"})
    Page<LectureSession> findAll(Specification<LectureSession> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"subject", "section", "section.batch", "faculty"})
    Optional<LectureSession> findById(Long id);
}
