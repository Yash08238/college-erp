package com.college.erp.academic.repository;

import com.college.erp.academic.domain.AcademicYear;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AcademicYearRepository
        extends JpaRepository<AcademicYear, Long>, JpaSpecificationExecutor<AcademicYear> {

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    /**
     * Clears the current flag on every row. Written as native SQL because {@code is_current} is
     * guarded by a partial unique index, so the database state is the contract, not the entity
     * graph; the statement also touches {@code updated_at} to keep auditing honest.
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "update academic_years set is_current = false, updated_at = now() "
            + "where is_current = true", nativeQuery = true)
    int clearCurrentFlag();

    /** Same as {@link #clearCurrentFlag()} but leaves the given row untouched. */
    @Modifying(flushAutomatically = true)
    @Query(value = "update academic_years set is_current = false, updated_at = now() "
            + "where is_current = true and id <> :id", nativeQuery = true)
    int clearCurrentFlagExcept(@Param("id") Long id);
}
