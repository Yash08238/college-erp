package com.college.erp.admission.repository;

import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    long countBySectionIdAndStatus(Long sectionId, EnrollmentStatus status);

    long countByBatchIdAndStatus(Long batchId, EnrollmentStatus status);

    boolean existsByStudentIdAndStatus(Long studentId, EnrollmentStatus status);

    Optional<Enrollment> findFirstByStudentIdAndStatus(Long studentId, EnrollmentStatus status);

    /**
     * Transfer approval locks the student's active enrollment so two decisions cannot close the
     * same row twice. Only the enrollment row is locked — deliberately no fetch joins here, since
     * PostgreSQL would then lock the old batch and section rows as well and a pair of transfers in
     * opposite directions could deadlock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Enrollment e "
            + "where e.student.id = :studentId and e.status = :status")
    Optional<Enrollment> findActiveForUpdate(
            @Param("studentId") Long studentId, @Param("status") EnrollmentStatus status);

    /**
     * Roster source for attendance: every active student of a section with the login and profile
     * already fetched, so marking a lecture does not trigger one query per student.
     */
    @Query("select e from Enrollment e "
            + "join fetch e.student student "
            + "join fetch student.user "
            + "where e.section.id = :sectionId and e.status = :status "
            + "order by student.fullName asc, student.enrollmentNumber asc")
    List<Enrollment> findWithStudentsBySectionAndStatus(
            @Param("sectionId") Long sectionId, @Param("status") EnrollmentStatus status);
}
