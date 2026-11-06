package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Course;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CourseRepository
        extends JpaRepository<Course, Long>, JpaSpecificationExecutor<Course> {

    boolean existsByProgramId(Long programId);

    boolean existsByProgramIdAndCodeIgnoreCase(Long programId, String code);

    boolean existsByProgramIdAndCodeIgnoreCaseAndIdNot(Long programId, String code, Long id);
}
