package com.college.erp.admission.repository;

import com.college.erp.admission.domain.AdmissionApplication;
import com.college.erp.admission.domain.ApplicationStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdmissionApplicationRepository
        extends JpaRepository<AdmissionApplication, Long>,
                JpaSpecificationExecutor<AdmissionApplication> {

    /** Duplicate protection: the same applicant may hold at most one open application. */
    boolean existsByEmailIgnoreCaseAndStatusIn(String email, Collection<ApplicationStatus> statuses);

    long countByStatus(ApplicationStatus status);

    /**
     * Decision-time row lock so two officers cannot approve the same application
     * concurrently; the status re-check inside the transaction closes the race.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AdmissionApplication a where a.id = :id")
    Optional<AdmissionApplication> findByIdForUpdate(@Param("id") Long id);
}
