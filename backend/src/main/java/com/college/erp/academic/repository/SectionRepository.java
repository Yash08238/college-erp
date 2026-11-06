package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Section;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface SectionRepository
        extends JpaRepository<Section, Long>, JpaSpecificationExecutor<Section> {

    boolean existsByBatchId(Long batchId);

    boolean existsByBatchIdAndNameIgnoreCase(Long batchId, String name);

    boolean existsByBatchIdAndNameIgnoreCaseAndIdNot(Long batchId, String name, Long id);
}
