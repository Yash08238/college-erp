package com.college.erp.attendance.service;

import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.common.exception.ForbiddenOperationException;
import org.springframework.stereotype.Component;

/**
 * Resolves the signed-in account to its student profile and active section.
 *
 * <p>Every student-facing read starts here so a missing profile or enrollment produces one clear
 * 403 instead of an empty list that hides an account problem.
 */
@Component
public class StudentContext {

    private final StudentRepository studentRepository;
    private final EnrollmentRepository enrollmentRepository;

    public StudentContext(
            StudentRepository studentRepository, EnrollmentRepository enrollmentRepository) {
        this.studentRepository = studentRepository;
        this.enrollmentRepository = enrollmentRepository;
    }

    public Student requireByUserId(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ForbiddenOperationException(
                        "No student profile is linked to this account."));
    }

    public Long requireActiveSectionId(Long userId) {
        Student student = requireByUserId(userId);
        return enrollmentRepository
                .findFirstByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE)
                .map(enrollment -> enrollment.getSection().getId())
                .orElseThrow(() -> new ForbiddenOperationException(
                        "This account has no active enrollment, so there is nothing to show."));
    }
}
