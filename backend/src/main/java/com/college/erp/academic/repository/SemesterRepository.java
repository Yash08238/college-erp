package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Semester;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SemesterRepository
        extends JpaRepository<Semester, Long>, JpaSpecificationExecutor<Semester> {

    boolean existsByCourseId(Long courseId);

    boolean existsByCourseIdAndNumber(Long courseId, int number);

    boolean existsByCourseIdAndNumberAndIdNot(Long courseId, int number, Long id);
}
