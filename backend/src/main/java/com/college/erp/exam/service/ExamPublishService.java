package com.college.erp.exam.service;

import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.domain.ExamResult;
import com.college.erp.exam.dto.ExamResponse;
import com.college.erp.exam.dto.PublishExamResponse;
import com.college.erp.exam.repository.ExamRepository;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Explicit publication of results.
 *
 * <p>Publication is refused while any actively enrolled student has no result, because a published
 * marksheet with holes is worse than no marksheet: the missing student cannot tell whether they
 * failed or were forgotten. The flip, the audit row and the student notifications share one
 * transaction.
 */
@Service
public class ExamPublishService {

    private static final int MAX_LISTED_ENROLLMENTS = 5;

    private final ExamService examService;
    private final ExamRepository examRepository;
    private final ExamResultRepository examResultRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditRecorder auditRecorder;
    private final ResultNotifier resultNotifier;

    public ExamPublishService(
            ExamService examService,
            ExamRepository examRepository,
            ExamResultRepository examResultRepository,
            EnrollmentRepository enrollmentRepository,
            UserAccountRepository userAccountRepository,
            AuditRecorder auditRecorder,
            ResultNotifier resultNotifier) {
        this.examService = examService;
        this.examRepository = examRepository;
        this.examResultRepository = examResultRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userAccountRepository = userAccountRepository;
        this.auditRecorder = auditRecorder;
        this.resultNotifier = resultNotifier;
    }

    @Transactional
    public PublishExamResponse publish(Long examId, AppUserDetails principal) {
        Exam exam = examService.lockForWrite(examId);
        if (exam.isPublished()) {
            throw new ConflictException(
                    "Results for this exam were already published on " + exam.getPublishedAt() + ".");
        }
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionAndStatus(
                exam.getSection().getId(), EnrollmentStatus.ACTIVE);
        if (enrollments.isEmpty()) {
            throw new BusinessRuleException("Section " + exam.getSection().getName()
                    + " has no active students, so there are no results to publish.");
        }
        List<ExamResult> results = examResultRepository.findWithStudentsByExamId(examId);
        Set<Long> gradedStudentIds = results.stream()
                .map(result -> result.getStudent().getId())
                .collect(Collectors.toSet());
        List<String> missing = enrollments.stream()
                .map(Enrollment::getStudent)
                .filter(student -> !gradedStudentIds.contains(student.getId()))
                .map(Student::getEnrollmentNumber)
                .toList();
        if (!missing.isEmpty()) {
            throw new ConflictException("Results cannot be published: " + missing.size()
                    + " active student(s) have no marks yet ("
                    + String.join(", ", missing.stream().limit(MAX_LISTED_ENROLLMENTS).toList())
                    + (missing.size() > MAX_LISTED_ENROLLMENTS ? ", ..." : "") + ").");
        }

        UserAccount actor = requireActor(principal.getId());
        exam.setPublishedAt(Instant.now());
        exam.setPublishedBy(actor);
        examRepository.save(exam);

        auditRecorder.record(
                principal.getId(),
                "EXAM_PUBLISHED",
                "EXAM",
                exam.getId(),
                "Published " + results.size() + " results of " + exam.getSubject().getCode()
                        + " (" + exam.getName() + ") for section " + exam.getSection().getName()
                        + ".");
        int notified = resultNotifier.resultsPublished(exam, enrollments.stream()
                .map(Enrollment::getStudent)
                .toList());
        return new PublishExamResponse(
                ExamResponse.from(exam, results.size()), results.size(), notified);
    }

    private UserAccount requireActor(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated account " + actorId + " no longer exists."));
    }
}
