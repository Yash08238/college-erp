package com.college.erp.transfer.service;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.SubjectPrerequisiteRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.domain.Student;
import com.college.erp.common.exception.BusinessRuleException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Phase 4 prerequisite gate: a transfer is allowed only when the student's current course
 * offers every subject that the target course's subjects require as a prerequisite.
 *
 * <p>With no marks recorded before Phase 6, "the student could have studied it" is the only
 * claim the system can honestly make. Phase 6 replaces this bean with a marks-based
 * implementation behind the same {@link TransferPrerequisitePolicy} interface.
 */
@Component
public class CourseCoveragePrerequisitePolicy implements TransferPrerequisitePolicy {

    private final SubjectRepository subjectRepository;
    private final SubjectPrerequisiteRepository prerequisiteRepository;

    public CourseCoveragePrerequisitePolicy(
            SubjectRepository subjectRepository,
            SubjectPrerequisiteRepository prerequisiteRepository) {
        this.subjectRepository = subjectRepository;
        this.prerequisiteRepository = prerequisiteRepository;
    }

    @Override
    public void verify(Student student, Course currentCourse, Course targetCourse) {
        List<Subject> prerequisites =
                prerequisiteRepository.findPrerequisiteSubjectsForCourse(targetCourse.getId());
        if (prerequisites.isEmpty()) {
            return;
        }
        Set<Long> offered = new HashSet<>(
                subjectRepository.findActiveIdsByCourseId(currentCourse.getId()));
        List<String> missing = prerequisites.stream()
                .filter(prerequisite -> !offered.contains(prerequisite.getId()))
                .map(Subject::getCode)
                .sorted()
                .toList();
        if (!missing.isEmpty()) {
            throw new BusinessRuleException(
                    "Transfer to '" + targetCourse.getName() + "' requires prerequisite subjects that '"
                            + currentCourse.getName() + "' does not offer: "
                            + String.join(", ", missing));
        }
    }
}
