package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Subject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SubjectRepository
        extends JpaRepository<Subject, Long>, JpaSpecificationExecutor<Subject> {

    boolean existsByCourseId(Long courseId);

    boolean existsByCourseIdAndCodeIgnoreCase(Long courseId, String code);

    boolean existsByCourseIdAndCodeIgnoreCaseAndIdNot(Long courseId, String code, Long id);
}
