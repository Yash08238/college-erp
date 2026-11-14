package com.college.erp.admission.repository;

import com.college.erp.admission.domain.Student;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudentRepository extends JpaRepository<Student, Long> {

    boolean existsByEnrollmentNumber(String enrollmentNumber);

    boolean existsByUserId(Long userId);

    /** Attendance screens resolve the signed-in account to its student profile once per request. */
    @EntityGraph(attributePaths = {"user"})
    Optional<Student> findByUserId(Long userId);
}
