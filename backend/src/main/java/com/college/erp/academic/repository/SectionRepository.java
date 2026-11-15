package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Section;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SectionRepository
        extends JpaRepository<Section, Long>, JpaSpecificationExecutor<Section> {

    boolean existsByBatchId(Long batchId);

    boolean existsByBatchIdAndNameIgnoreCase(Long batchId, String name);

    boolean existsByBatchIdAndNameIgnoreCaseAndIdNot(Long batchId, String name, Long id);

    /**
     * Seat accounting for a transfer decision: locking the row serialises two approvals
     * competing for the last seat. No fetch join, so only the section row is locked.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Section s where s.id = :id")
    Optional<Section> findByIdForUpdate(@Param("id") Long id);
}
