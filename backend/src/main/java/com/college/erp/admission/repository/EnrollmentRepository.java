package com.college.erp.admission.repository;

import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    long countBySectionIdAndStatus(Long sectionId, EnrollmentStatus status);

    long countByBatchIdAndStatus(Long batchId, EnrollmentStatus status);

    boolean existsByStudentIdAndStatus(Long studentId, EnrollmentStatus status);
}
