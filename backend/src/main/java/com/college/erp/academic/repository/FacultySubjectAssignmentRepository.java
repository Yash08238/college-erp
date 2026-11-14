package com.college.erp.academic.repository;

import com.college.erp.academic.domain.FacultySubjectAssignment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface FacultySubjectAssignmentRepository
        extends JpaRepository<FacultySubjectAssignment, Long>,
        JpaSpecificationExecutor<FacultySubjectAssignment> {

    /**
     * The list endpoint maps faculty, subject, academic year and section per row; without the
     * graph each row costs four extra selects, which turns a page of 100 into hundreds of queries.
     * All four are to-one associations, so paging stays correct.
     */
    @Override
    @EntityGraph(attributePaths = {"faculty", "subject", "academicYear", "section"})
    Page<FacultySubjectAssignment> findAll(
            Specification<FacultySubjectAssignment> specification, Pageable pageable);

    boolean existsByFacultyId(Long facultyUserId);

    boolean existsBySubjectId(Long subjectId);

    boolean existsBySectionId(Long sectionId);

    boolean existsByAcademicYearId(Long academicYearId);

    boolean existsByFacultyIdAndSubjectIdAndAcademicYearIdAndSectionId(
            Long facultyUserId, Long subjectId, Long academicYearId, Long sectionId);

    boolean existsByFacultyIdAndSubjectIdAndAcademicYearIdAndSectionIdAndIdNot(
            Long facultyUserId, Long subjectId, Long academicYearId, Long sectionId, Long id);

    /** Guard for lecture creation: only an active allocation may be scheduled. */
    boolean existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
            Long facultyUserId, Long subjectId, Long sectionId, Long academicYearId);
}
