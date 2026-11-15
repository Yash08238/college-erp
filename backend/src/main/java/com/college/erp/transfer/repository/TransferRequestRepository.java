package com.college.erp.transfer.repository;

import com.college.erp.transfer.domain.TransferRequest;
import com.college.erp.transfer.domain.TransferStatus;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransferRequestRepository
        extends JpaRepository<TransferRequest, Long>, JpaSpecificationExecutor<TransferRequest> {

    boolean existsByStudentIdAndStatus(Long studentId, TransferStatus status);

    /**
     * Everything a response needs, fetched in one query: a page of requests would otherwise
     * trigger a handful of lazy loads per row.
     */
    @Override
    @EntityGraph(attributePaths = {
            "student", "student.user", "fromEnrollment.program", "fromEnrollment.batch.course",
            "fromEnrollment.section", "fromEnrollment.academicYear", "toBatch.course",
            "toBatch.academicYear", "toSection", "decidedBy"})
    Optional<TransferRequest> findById(Long id);

    @EntityGraph(attributePaths = {
            "student", "student.user", "fromEnrollment.program", "fromEnrollment.batch.course",
            "fromEnrollment.section", "fromEnrollment.academicYear", "toBatch.course",
            "toBatch.academicYear", "toSection", "decidedBy"})
    Page<TransferRequest> findByStudentId(Long studentId, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {
            "student", "student.user", "fromEnrollment.program", "fromEnrollment.batch.course",
            "fromEnrollment.section", "fromEnrollment.academicYear", "toBatch.course",
            "toBatch.academicYear", "toSection", "decidedBy"})
    Page<TransferRequest> findAll(Specification<TransferRequest> specification, Pageable pageable);

    /**
     * Decision-time row lock so two administrators cannot decide the same request at once; the
     * status re-check inside the transaction closes the race.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from TransferRequest t where t.id = :id")
    Optional<TransferRequest> findByIdForUpdate(@Param("id") Long id);
}
