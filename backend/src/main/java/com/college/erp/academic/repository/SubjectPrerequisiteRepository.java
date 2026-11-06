package com.college.erp.academic.repository;

import com.college.erp.academic.domain.SubjectPrerequisite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SubjectPrerequisiteRepository
        extends JpaRepository<SubjectPrerequisite, Long>, JpaSpecificationExecutor<SubjectPrerequisite> {

    boolean existsBySubjectId(Long subjectId);

    boolean existsByPrerequisiteSubjectId(Long prerequisiteSubjectId);

    boolean existsBySubjectIdAndPrerequisiteSubjectId(Long subjectId, Long prerequisiteSubjectId);
}
