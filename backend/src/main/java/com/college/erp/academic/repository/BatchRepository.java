package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Batch;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface BatchRepository
        extends JpaRepository<Batch, Long>, JpaSpecificationExecutor<Batch> {

    boolean existsByCourseId(Long courseId);

    boolean existsByAcademicYearId(Long academicYearId);

    boolean existsByCourseIdAndAcademicYearIdAndNameIgnoreCase(
            Long courseId, Long academicYearId, String name);

    boolean existsByCourseIdAndAcademicYearIdAndNameIgnoreCaseAndIdNot(
            Long courseId, Long academicYearId, String name, Long id);
}
