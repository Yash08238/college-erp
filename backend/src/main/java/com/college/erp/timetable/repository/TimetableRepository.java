package com.college.erp.timetable.repository;

import com.college.erp.timetable.domain.Timetable;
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

public interface TimetableRepository
        extends JpaRepository<Timetable, Long>, JpaSpecificationExecutor<Timetable> {

    boolean existsBySectionId(Long sectionId);

    /** Response rows label the section, its batch, the course and the academic year. */
    @EntityGraph(attributePaths = {
            "section", "section.batch", "section.batch.course",
            "section.batch.academicYear", "publishedBy"})
    Optional<Timetable> findBySectionId(Long sectionId);

    @Override
    @EntityGraph(attributePaths = {
            "section", "section.batch", "section.batch.course",
            "section.batch.academicYear", "publishedBy"})
    Page<Timetable> findAll(Specification<Timetable> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {
            "section", "section.batch", "section.batch.course",
            "section.batch.academicYear", "publishedBy"})
    Optional<Timetable> findById(Long id);

    /**
     * Publishing lock: two coordinators pressing publish on the same header serialise here, so the
     * second one sees the PUBLISHED status instead of generating the sessions twice.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Timetable t where t.id = :id")
    Optional<Timetable> findByIdForUpdate(@Param("id") Long id);
}
