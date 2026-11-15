package com.college.erp.academic.repository;

import com.college.erp.academic.domain.Batch;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BatchRepository
        extends JpaRepository<Batch, Long>, JpaSpecificationExecutor<Batch> {

    boolean existsByCourseId(Long courseId);

    boolean existsByAcademicYearId(Long academicYearId);

    boolean existsByCourseIdAndAcademicYearIdAndNameIgnoreCase(
            Long courseId, Long academicYearId, String name);

    boolean existsByCourseIdAndAcademicYearIdAndNameIgnoreCaseAndIdNot(
            Long courseId, Long academicYearId, String name, Long id);

    /**
     * Transfer approval locks the target batch before the target section, so the batch seat
     * count cannot be raced either. The lock order is fixed: request → batch → section.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Batch b where b.id = :id")
    Optional<Batch> findByIdForUpdate(@Param("id") Long id);
}
