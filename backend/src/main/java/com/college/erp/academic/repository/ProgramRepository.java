package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Program;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ProgramRepository
        extends JpaRepository<Program, Long>, JpaSpecificationExecutor<Program> {

    boolean existsByDepartmentId(Long departmentId);

    boolean existsByDepartmentIdAndCodeIgnoreCase(Long departmentId, String code);

    boolean existsByDepartmentIdAndCodeIgnoreCaseAndIdNot(Long departmentId, String code, Long id);
}
