package com.college.erp.transfer.service;

import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.transfer.domain.TransferRequest;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Rules shared by submission and decision, so a request that passed at submission is judged the
 * same way when it is decided. Seat counts are only authoritative when called under the locks
 * taken by {@link TransferDecisionService}.
 */
@Component
public class TransferRules {

    private final BatchRepository batchRepository;
    private final SectionRepository sectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final UserAccountRepository userAccountRepository;
    private final TransferPrerequisitePolicy prerequisitePolicy;

    public TransferRules(
            BatchRepository batchRepository,
            SectionRepository sectionRepository,
            EnrollmentRepository enrollmentRepository,
            StudentRepository studentRepository,
            UserAccountRepository userAccountRepository,
            TransferPrerequisitePolicy prerequisitePolicy) {
        this.batchRepository = batchRepository;
        this.sectionRepository = sectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.studentRepository = studentRepository;
        this.userAccountRepository = userAccountRepository;
        this.prerequisitePolicy = prerequisitePolicy;
    }

    public Student requireStudent(Long userId) {
        return studentRepository.findByUserId(userId)
                .orElseThrow(() -> new ForbiddenOperationException(
                        "No student profile is linked to this account."));
    }

    public Enrollment requireActiveEnrollment(Student student) {
        return enrollmentRepository
                .findFirstByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE)
                .orElseThrow(() -> new ForbiddenOperationException(
                        "This account has no active enrollment, so it cannot request a transfer."));
    }

    public Batch requireTargetBatch(Long batchId) {
        Batch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new InvalidRequestException(
                        "Batch " + batchId + " does not exist"));
        if (!batch.isActive()) {
            throw new BusinessRuleException("Batch '" + batch.getName() + "' is inactive");
        }
        return batch;
    }

    public Section requireTargetSection(Batch batch, Long sectionId) {
        Section section = sectionRepository.findById(sectionId)
                .orElseThrow(() -> new InvalidRequestException(
                        "Section " + sectionId + " does not exist"));
        if (!section.getBatch().getId().equals(batch.getId())) {
            throw new InvalidRequestException("Section does not belong to the chosen batch");
        }
        if (!section.isActive()) {
            throw new BusinessRuleException("Section '" + section.getName() + "' is inactive");
        }
        return section;
    }

    public void requireSeats(Batch batch, Section section) {
        long sectionSeats = enrollmentRepository
                .countBySectionIdAndStatus(section.getId(), EnrollmentStatus.ACTIVE);
        if (sectionSeats >= section.getSeatLimit()) {
            throw new BusinessRuleException("Section '" + section.getName() + "' has no seats left");
        }
        long batchSeats = enrollmentRepository
                .countByBatchIdAndStatus(batch.getId(), EnrollmentStatus.ACTIVE);
        if (batchSeats >= batch.getSeatLimit()) {
            throw new BusinessRuleException("Batch '" + batch.getName() + "' has no seats left");
        }
    }

    public void requirePrerequisite(Student student, Enrollment current, Course targetCourse) {
        prerequisitePolicy.verify(student, current.getBatch().getCourse(), targetCourse);
    }

    public void requirePending(TransferRequest request) {
        if (request.getStatus().isDecided()) {
            throw new ConflictException("Transfer request " + request.getId() + " is already "
                    + request.getStatus().name().toLowerCase(Locale.ROOT));
        }
    }

    public UserAccount actorAccount(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", actorId));
    }
}
