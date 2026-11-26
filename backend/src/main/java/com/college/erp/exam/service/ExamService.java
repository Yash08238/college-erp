package com.college.erp.exam.service;

import com.college.erp.academic.domain.FacultySubjectAssignment;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import com.college.erp.exam.domain.Exam;
import com.college.erp.exam.dto.ExamRequest;
import com.college.erp.exam.dto.ExamResponse;
import com.college.erp.exam.repository.ExamRepository;
import com.college.erp.exam.repository.ExamResultCount;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.RoleCode;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Exam setup and scoped reading.
 *
 * <p>Visibility is decided here rather than in the controller: a faculty member only ever sees the
 * exams where an active allocation exists for the subject, section and academic year, which is the
 * same predicate that authorises marks entry. A faculty list therefore never shows an exam that
 * cannot be opened.
 */
@Service
@Transactional(readOnly = true)
public class ExamService {

    private static final Set<String> SORTABLE =
            Set.of("name", "publishedAt", "createdAt", "maxMarks");
    private static final Sort DEFAULT_SORT = Sort.by("createdAt").descending();
    private static final int MAX_NAME_LENGTH = 64;
    private static final BigDecimal MAX_ALLOWED_MARKS = new BigDecimal("9999.99");
    private static final int MARKS_SCALE = 2;

    private final ExamRepository examRepository;
    private final ExamResultRepository examResultRepository;
    private final SubjectRepository subjectRepository;
    private final SectionRepository sectionRepository;
    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;
    private final AuditRecorder auditRecorder;

    public ExamService(
            ExamRepository examRepository,
            ExamResultRepository examResultRepository,
            SubjectRepository subjectRepository,
            SectionRepository sectionRepository,
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository,
            AuditRecorder auditRecorder) {
        this.examRepository = examRepository;
        this.examResultRepository = examResultRepository;
        this.subjectRepository = subjectRepository;
        this.sectionRepository = sectionRepository;
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
        this.auditRecorder = auditRecorder;
    }

    public PageResponse<ExamResponse> list(
            int page,
            int size,
            String sort,
            String search,
            Long subjectId,
            Long sectionId,
            Boolean published,
            AppUserDetails principal) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, DEFAULT_SORT, SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        final Long facultyFilter = isFaculty(principal) ? principal.getId() : null;
        if (facultyFilter == null && !isSuperAdmin(principal)) {
            throw new ForbiddenOperationException("This role cannot read exams.");
        }
        Specification<Exam> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("subject").get("code")), like),
                        cb.like(cb.lower(root.get("subject").get("name")), like),
                        cb.like(cb.lower(root.get("section").get("name")), like)));
            }
            if (subjectId != null) {
                predicates.add(cb.equal(root.get("subject").get("id"), subjectId));
            }
            if (sectionId != null) {
                predicates.add(cb.equal(root.get("section").get("id"), sectionId));
            }
            if (published != null) {
                predicates.add(published
                        ? cb.isNotNull(root.get("publishedAt"))
                        : cb.isNull(root.get("publishedAt")));
            }
            if (facultyFilter != null) {
                Subquery<Long> allocation = query.subquery(Long.class);
                Root<FacultySubjectAssignment> assignment =
                        allocation.from(FacultySubjectAssignment.class);
                allocation.select(assignment.get("id"));
                allocation.where(cb.and(
                        cb.equal(assignment.get("faculty").get("id"), facultyFilter),
                        cb.equal(assignment.get("subject").get("id"),
                                root.get("subject").get("id")),
                        cb.equal(assignment.get("section").get("id"),
                                root.get("section").get("id")),
                        cb.equal(assignment.get("academicYear").get("id"),
                                root.get("section").get("batch").get("academicYear").get("id")),
                        cb.isTrue(assignment.get("active"))));
                predicates.add(cb.exists(allocation));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Exam> result = examRepository.findAll(specification, pageable);
        Map<Long, Long> counts = resultCounts(result.getContent());
        return PageResponse.from(result, exam ->
                ExamResponse.from(exam, counts.getOrDefault(exam.getId(), 0L)));
    }

    @Transactional
    public ExamResponse create(ExamRequest request, Long actorId) {
        Subject subject = subjectRepository.findById(request.subjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject", request.subjectId()));
        if (!subject.isActive()) {
            throw new BusinessRuleException(
                    "Subject " + subject.getCode() + " is inactive and cannot have exams.");
        }
        Section section = sectionRepository.findById(request.sectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Section", request.sectionId()));
        if (!section.isActive()) {
            throw new BusinessRuleException(
                    "Section " + section.getName() + " is inactive and cannot have exams.");
        }
        if (!subject.getCourse().getId().equals(section.getBatch().getCourse().getId())) {
            throw new BusinessRuleException("Subject " + subject.getCode() + " belongs to course "
                    + subject.getCourse().getCode() + ", not to the section's course "
                    + section.getBatch().getCourse().getCode() + ".");
        }
        String name = request.name().trim();
        if (name.isEmpty()) {
            throw new InvalidRequestException("An exam name is required.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new InvalidRequestException(
                    "The exam name must be at most " + MAX_NAME_LENGTH + " characters.");
        }
        BigDecimal maxMarks = request.maxMarks().setScale(MARKS_SCALE, RoundingMode.HALF_UP);
        BigDecimal passMarks = request.passMarks().setScale(MARKS_SCALE, RoundingMode.HALF_UP);
        if (maxMarks.signum() <= 0) {
            throw new InvalidRequestException("Maximum marks must be greater than zero.");
        }
        if (maxMarks.compareTo(MAX_ALLOWED_MARKS) > 0) {
            throw new InvalidRequestException(
                    "Maximum marks must be at most " + MAX_ALLOWED_MARKS + ".");
        }
        if (passMarks.signum() <= 0) {
            throw new InvalidRequestException("Passing marks must be greater than zero.");
        }
        if (passMarks.compareTo(maxMarks) > 0) {
            throw new InvalidRequestException(
                    "Passing marks (" + passMarks + ") cannot exceed the maximum ("
                            + maxMarks + ").");
        }
        if (examRepository.existsBySubjectIdAndSectionIdAndNameIgnoreCase(
                subject.getId(), section.getId(), name)) {
            throw new ConflictException("An exam named \"" + name + "\" already exists for "
                    + subject.getCode() + " in section " + section.getName() + ".");
        }

        Exam exam = new Exam();
        exam.setSubject(subject);
        exam.setSection(section);
        exam.setName(name);
        exam.setMaxMarks(maxMarks);
        exam.setPassMarks(passMarks);
        Exam saved = examRepository.save(exam);

        auditRecorder.record(
                actorId,
                "EXAM_CREATED",
                "EXAM",
                saved.getId(),
                "Created \"" + name + "\" for " + subject.getCode() + " in section "
                        + section.getName() + " with max " + maxMarks + " and pass " + passMarks
                        + ".");
        return ExamResponse.from(saved, 0L);
    }

    /** Loads an exam or fails with 404; also the entry point for the result services. */
    public Exam require(Long id) {
        return examRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exam", id));
    }

    /**
     * Takes a row lock on the exam for the caller's transaction. Marks entry and publication both
     * need it: two concurrent first entries must not both pass the "nothing entered yet" check.
     *
     * <p>Mandatory: {@code SELECT ... FOR UPDATE} inside a read-only transaction would fail on
     * PostgreSQL, so this must never be reachable from a read path.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Exam lockForWrite(Long id) {
        return examRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exam", id));
    }

    public void requireReadable(Exam exam, AppUserDetails principal) {
        if (isSuperAdmin(principal)) {
            return;
        }
        if (isFaculty(principal) && isAllocated(exam, principal.getId())) {
            return;
        }
        throw new ForbiddenOperationException(
                "Only the faculty member allocated to this subject and section, or an "
                        + "administrator, can read this exam.");
    }

    public void requireAllocatedFaculty(Exam exam, AppUserDetails principal) {
        if (!isFaculty(principal) || !isAllocated(exam, principal.getId())) {
            throw new ForbiddenOperationException("Only the faculty member allocated to "
                    + exam.getSubject().getCode() + " in section " + exam.getSection().getName()
                    + " may enter or change marks for this exam.");
        }
    }

    public boolean isAllocated(Exam exam, Long facultyUserId) {
        return facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        facultyUserId,
                        exam.getSubject().getId(),
                        exam.getSection().getId(),
                        exam.getSection().getBatch().getAcademicYear().getId());
    }

    static boolean isFaculty(AppUserDetails principal) {
        return RoleCode.FACULTY.name().equals(principal.getRoleCode());
    }

    static boolean isSuperAdmin(AppUserDetails principal) {
        return RoleCode.SUPER_ADMIN.name().equals(principal.getRoleCode());
    }

    private Map<Long, Long> resultCounts(List<Exam> exams) {
        if (exams.isEmpty()) {
            return Map.of();
        }
        List<Long> examIds = exams.stream().map(Exam::getId).toList();
        Map<Long, Long> counts = new HashMap<>();
        for (ExamResultCount row : examResultRepository.countByExamIds(examIds)) {
            counts.put(row.getExamId(), row.getTotal());
        }
        return counts;
    }
}
