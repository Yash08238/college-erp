package com.college.erp.exam.service;

import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.domain.ExamResult;
import com.college.erp.exam.domain.ExamResultCorrection;
import com.college.erp.exam.domain.ExamResultStatus;
import com.college.erp.exam.dto.ExamCorrectionResponse;
import com.college.erp.exam.dto.ExamDetailResponse;
import com.college.erp.exam.dto.ExamResponse;
import com.college.erp.exam.dto.ExamResultCorrectionRequest;
import com.college.erp.exam.dto.ExamRosterEntryResponse;
import com.college.erp.exam.dto.MarkItemRequest;
import com.college.erp.exam.dto.MarksEntryRequest;
import com.college.erp.exam.repository.ExamResultCorrectionRepository;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Marks entry and corrections.
 *
 * <p>Entry is a one-shot, whole-roster operation: the payload must cover every actively enrolled
 * student exactly once and a second entry is refused. Anything that changes afterwards goes through
 * {@link #correct}, which stores the previous marks, requires a reason, writes an audit row and
 * notifies the student, so a marksheet is never silently rewritten.
 */
@Service
public class ExamResultService {

    private static final int MAX_REASON_LENGTH = 400;
    private static final int MARKS_SCALE = 2;

    private final ExamService examService;
    private final ExamResultRepository examResultRepository;
    private final ExamResultCorrectionRepository examResultCorrectionRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditRecorder auditRecorder;
    private final ExamGrading examGrading;
    private final ResultNotifier resultNotifier;

    public ExamResultService(
            ExamService examService,
            ExamResultRepository examResultRepository,
            ExamResultCorrectionRepository examResultCorrectionRepository,
            EnrollmentRepository enrollmentRepository,
            UserAccountRepository userAccountRepository,
            AuditRecorder auditRecorder,
            ExamGrading examGrading,
            ResultNotifier resultNotifier) {
        this.examService = examService;
        this.examResultRepository = examResultRepository;
        this.examResultCorrectionRepository = examResultCorrectionRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.userAccountRepository = userAccountRepository;
        this.auditRecorder = auditRecorder;
        this.examGrading = examGrading;
        this.resultNotifier = resultNotifier;
    }

    @Transactional(readOnly = true)
    public ExamDetailResponse detail(Long examId, AppUserDetails principal) {
        Exam exam = examService.require(examId);
        examService.requireReadable(exam, principal);
        return buildDetail(exam);
    }

    @Transactional
    public ExamDetailResponse enter(
            Long examId, MarksEntryRequest request, AppUserDetails principal) {
        Exam exam = examService.lockForWrite(examId);
        examService.requireAllocatedFaculty(exam, principal);

        if (examResultRepository.countByExamId(examId) > 0) {
            throw new ConflictException(
                    "Marks for this exam are already entered. Use a correction to change one.");
        }
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionAndStatus(
                exam.getSection().getId(), EnrollmentStatus.ACTIVE);
        if (enrollments.isEmpty()) {
            throw new BusinessRuleException("Section " + exam.getSection().getName()
                    + " has no active students, so there are no marks to enter.");
        }

        Map<Long, MarkItemRequest> requested = new LinkedHashMap<>();
        for (MarkItemRequest item : request.results()) {
            if (requested.putIfAbsent(item.studentId(), item) != null) {
                throw new InvalidRequestException(
                        "Student " + item.studentId() + " appears more than once in the entry.");
            }
        }
        List<Long> unknown = requested.keySet().stream()
                .filter(studentId -> enrollments.stream()
                        .noneMatch(enrollment -> enrollment.getStudent().getId().equals(studentId)))
                .toList();
        if (!unknown.isEmpty()) {
            throw new InvalidRequestException("These students are not actively enrolled in section "
                    + exam.getSection().getName() + ": " + joinIds(unknown));
        }
        List<String> missing = enrollments.stream()
                .map(Enrollment::getStudent)
                .filter(student -> !requested.containsKey(student.getId()))
                .map(Student::getEnrollmentNumber)
                .toList();
        if (!missing.isEmpty()) {
            throw new InvalidRequestException("Marks are missing for " + missing.size()
                    + " active student(s) of section " + exam.getSection().getName() + ": "
                    + String.join(", ", missing));
        }

        // Validate every row before writing anything, so an out-of-range mark fails with a 400
        // even when the sheet is otherwise complete.
        Map<Long, BigDecimal> marksByStudent = new LinkedHashMap<>();
        for (Enrollment enrollment : enrollments) {
            Student student = enrollment.getStudent();
            MarkItemRequest item = requested.get(student.getId());
            boolean absent = Boolean.TRUE.equals(item.absent());
            marksByStudent.put(student.getId(), resolveMarks(
                    item.marks(), absent, exam.getMaxMarks(),
                    "Student " + student.getEnrollmentNumber()));
        }
        UserAccount actor = requireActor(principal.getId());
        Instant now = Instant.now();
        List<ExamResult> results = enrollments.stream().map(enrollment -> {
            Student student = enrollment.getStudent();
            MarkItemRequest item = requested.get(student.getId());
            boolean absent = Boolean.TRUE.equals(item.absent());
            BigDecimal marks = marksByStudent.get(student.getId());
            ExamGrading.Grade grade = absent
                    ? examGrading.absentGrade()
                    : examGrading.gradeFor(marks, exam.getMaxMarks());
            ExamResult result = new ExamResult();
            result.setExam(exam);
            result.setStudent(student);
            result.setMarksObtained(marks);
            result.setAbsent(absent);
            result.setGrade(grade.grade());
            result.setGradePoints(grade.points());
            result.setStatus(absent
                    ? ExamResultStatus.FAIL
                    : examGrading.statusFor(marks, exam.getPassMarks()));
            result.setEnteredBy(actor);
            result.setEnteredAt(now);
            return result;
        }).toList();
        examResultRepository.saveAll(results);

        auditRecorder.record(
                principal.getId(),
                "EXAM_MARKS_ENTERED",
                "EXAM",
                exam.getId(),
                "Entered marks for " + results.size() + " students of " + exam.getSubject().getCode()
                        + " (" + exam.getName() + "): " + countByStatus(results) + ".");
        return buildDetail(exam);
    }

    @Transactional
    public ExamRosterEntryResponse correct(
            Long examId,
            Long resultId,
            ExamResultCorrectionRequest request,
            AppUserDetails principal) {
        // Row lock: two corrections of the same result must not both start from the same
        // previous marks, or the history would claim a transition that never happened.
        ExamResult result = examResultRepository.findByIdForUpdate(resultId)
                .orElseThrow(() -> new ResourceNotFoundException("Exam result", resultId));
        if (!result.getExam().getId().equals(examId)) {
            throw new ResourceNotFoundException(
                    "Exam result " + resultId + " of exam " + examId);
        }
        examService.requireAllocatedFaculty(result.getExam(), principal);

        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.isEmpty()) {
            throw new InvalidRequestException("A correction requires a reason.");
        }
        if (reason.length() > MAX_REASON_LENGTH) {
            throw new InvalidRequestException(
                    "The reason must be at most " + MAX_REASON_LENGTH + " characters.");
        }

        Student student = result.getStudent();
        boolean previousAbsent = result.isAbsent();
        BigDecimal previousMarks = result.getMarksObtained();
        boolean newAbsent = Boolean.TRUE.equals(request.absent());
        BigDecimal newMarks = resolveMarks(request.marks(), newAbsent,
                result.getExam().getMaxMarks(), "Student " + student.getEnrollmentNumber());
        if (previousAbsent == newAbsent && sameMarks(previousMarks, newMarks)) {
            throw new InvalidRequestException(
                    "The new marks are the same as the current marks; no correction was recorded.");
        }

        ExamGrading.Grade grade = newAbsent
                ? examGrading.absentGrade()
                : examGrading.gradeFor(newMarks, result.getExam().getMaxMarks());
        ExamResultStatus newStatus = newAbsent
                ? ExamResultStatus.FAIL
                : examGrading.statusFor(newMarks, result.getExam().getPassMarks());

        UserAccount actor = requireActor(principal.getId());
        Instant now = Instant.now();
        ExamResultCorrection correction = new ExamResultCorrection();
        correction.setExamResult(result);
        correction.setPreviousMarks(previousMarks);
        correction.setNewMarks(newMarks);
        correction.setPreviousAbsent(previousAbsent);
        correction.setNewAbsent(newAbsent);
        correction.setPreviousGrade(result.getGrade());
        correction.setNewGrade(grade.grade());
        correction.setPreviousStatus(result.getStatus());
        correction.setNewStatus(newStatus);
        correction.setReason(reason);
        correction.setCorrectedBy(actor);
        correction.setCorrectedAt(now);
        examResultCorrectionRepository.save(correction);

        // The result carries the current state and the last actor; the correction row carries history.
        result.setMarksObtained(newMarks);
        result.setAbsent(newAbsent);
        result.setGrade(grade.grade());
        result.setGradePoints(grade.points());
        result.setStatus(newStatus);
        result.setEnteredBy(actor);
        result.setEnteredAt(now);
        examResultRepository.save(result);

        auditRecorder.record(
                principal.getId(),
                "EXAM_RESULT_CORRECTED",
                "EXAM_RESULT",
                result.getId(),
                "Marks " + describe(previousMarks, previousAbsent) + " -> "
                        + describe(newMarks, newAbsent) + " for student "
                        + student.getEnrollmentNumber() + " in " + result.getExam().getSubject().getCode()
                        + " (" + result.getExam().getName() + "). Reason: " + reason);
        resultNotifier.resultCorrected(
                result.getExam(), student, previousMarks, newMarks, newAbsent, reason);
        return toEntry(result);
    }

    @Transactional(readOnly = true)
    public List<ExamCorrectionResponse> corrections(Long examId, AppUserDetails principal) {
        Exam exam = examService.require(examId);
        examService.requireReadable(exam, principal);
        return examResultCorrectionRepository.findWithActorByExamId(examId).stream()
                .map(ExamCorrectionResponse::from)
                .toList();
    }

    private ExamDetailResponse buildDetail(Exam exam) {
        List<Enrollment> enrollments = enrollmentRepository.findWithStudentsBySectionAndStatus(
                exam.getSection().getId(), EnrollmentStatus.ACTIVE);
        Map<Long, ExamResult> resultsByStudent =
                examResultRepository.findWithStudentsByExamId(exam.getId()).stream()
                        .collect(Collectors.toMap(
                                result -> result.getStudent().getId(),
                                Function.identity(),
                                (first, second) -> first,
                                LinkedHashMap::new));
        List<ExamRosterEntryResponse> entries = enrollments.stream()
                .map(enrollment -> {
                    Student student = enrollment.getStudent();
                    ExamResult result = resultsByStudent.get(student.getId());
                    return result == null ? blankEntry(student) : toEntry(result);
                })
                .toList();
        return new ExamDetailResponse(
                ExamResponse.from(exam, resultsByStudent.size()),
                !resultsByStudent.isEmpty(),
                entries);
    }

    private static ExamRosterEntryResponse blankEntry(Student student) {
        return new ExamRosterEntryResponse(
                student.getId(),
                student.getEnrollmentNumber(),
                student.getFullName(),
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null);
    }

    private static ExamRosterEntryResponse toEntry(ExamResult result) {
        BigDecimal percentage = result.isAbsent()
                ? null
                : ExamGrading.percentage(
                        result.getMarksObtained(), result.getExam().getMaxMarks());
        return new ExamRosterEntryResponse(
                result.getStudent().getId(),
                result.getStudent().getEnrollmentNumber(),
                result.getStudent().getFullName(),
                result.getId(),
                result.getMarksObtained(),
                result.isAbsent(),
                percentage,
                result.getGrade(),
                result.getGradePoints(),
                result.getStatus(),
                result.getEnteredBy().getFullName(),
                result.getEnteredAt());
    }

    /**
     * Keeps absence and marks mutually exclusive and bounds marks by the exam's maximum, which a
     * row-level database constraint cannot express because the bound lives on the parent row.
     */
    private static BigDecimal resolveMarks(
            BigDecimal supplied, boolean absent, BigDecimal maxMarks, String label) {
        if (absent) {
            if (supplied != null) {
                throw new InvalidRequestException(
                        label + " is marked absent, so no marks may be supplied.");
            }
            return null;
        }
        if (supplied == null) {
            throw new InvalidRequestException(
                    label + " needs marks unless the student is marked absent.");
        }
        BigDecimal marks = supplied.setScale(MARKS_SCALE, RoundingMode.HALF_UP);
        if (marks.signum() < 0) {
            throw new InvalidRequestException("Marks cannot be negative (" + label + ").");
        }
        if (marks.compareTo(maxMarks) > 0) {
            throw new InvalidRequestException("Marks " + marks + " for " + label
                    + " exceed the maximum of " + maxMarks + ".");
        }
        return marks;
    }

    private static boolean sameMarks(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.compareTo(right) == 0;
    }

    private static String describe(BigDecimal marks, boolean absent) {
        return absent ? "absent" : String.valueOf(marks);
    }

    private static String countByStatus(List<ExamResult> results) {
        long passed = results.stream()
                .filter(result -> result.getStatus() == ExamResultStatus.PASS)
                .count();
        long absent = results.stream().filter(ExamResult::isAbsent).count();
        return "pass=" + passed + ", fail=" + (results.size() - passed) + ", absent=" + absent;
    }

    private UserAccount requireActor(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException(
                        "Authenticated account " + actorId + " no longer exists."));
    }

    private static String joinIds(List<Long> ids) {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(", "));
    }
}
