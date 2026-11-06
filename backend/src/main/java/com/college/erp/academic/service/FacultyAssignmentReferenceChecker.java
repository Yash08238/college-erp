package com.college.erp.academic.service;

import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.security.port.UserReferenceChecker;
import org.springframework.stereotype.Service;

/**
 * Answers the security module's "is this account still referenced?" question for Phase 1: an
 * account referenced by a faculty allocation must be deactivated instead of deleted.
 */
@Service
public class FacultyAssignmentReferenceChecker implements UserReferenceChecker {

    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    public FacultyAssignmentReferenceChecker(
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository) {
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
    }

    @Override
    public boolean isReferenced(Long userId) {
        return facultySubjectAssignmentRepository.existsByFacultyId(userId);
    }
}
