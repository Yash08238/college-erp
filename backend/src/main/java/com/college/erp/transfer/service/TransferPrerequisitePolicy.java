package com.college.erp.transfer.service;

import com.college.erp.academic.domain.Course;
import com.college.erp.admission.domain.Student;

/**
 * Gate that decides whether a student may move to a course.
 *
 * <p>It is a port because the honest answer changes once results exist: with no marks (until
 * Phase 6) the only verifiable question is whether the student's current course could have
 * covered the target course's prerequisites.
 */
public interface TransferPrerequisitePolicy {

    /**
     * @throws com.college.erp.common.exception.BusinessRuleException when the target course
     *         cannot be entered from the student's current course
     */
    void verify(Student student, Course currentCourse, Course targetCourse);
}
