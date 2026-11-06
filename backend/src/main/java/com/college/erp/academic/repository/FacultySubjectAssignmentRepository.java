package com.college.erp.academic.repository;

import com.college.erp.academic.domain.FacultySubjectAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface FacultySubjectAssignmentRepository
        extends JpaRepository<FacultySubjectAssignment, Long>,
        JpaSpecificationExecutor<FacultySubjectAssignment> {

    boolean existsByFacultyId(Long facultyUserId);

    boolean existsBySubjectId(Long subjectId);

    boolean existsBySectionId(Long sectionId);

    boolean existsByAcademicYearId(Long academicYearId);

    boolean existsByFacultyIdAndSubjectIdAndAcademicYearIdAndSectionId(
            Long facultyUserId, Long subjectId, Long academicYearId, Long sectionId);

    boolean existsByFacultyIdAndSubjectIdAndAcademicYearIdAndSectionIdAndIdNot(
            Long facultyUserId, Long subjectId, Long academicYearId, Long sectionId, Long id);
}
