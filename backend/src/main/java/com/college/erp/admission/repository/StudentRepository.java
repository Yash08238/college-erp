package com.college.erp.admission.repository;

import com.college.erp.admission.domain.Student;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentRepository extends JpaRepository<Student, Long> {

    boolean existsByEnrollmentNumber(String enrollmentNumber);

    boolean existsByUserId(Long userId);
}
