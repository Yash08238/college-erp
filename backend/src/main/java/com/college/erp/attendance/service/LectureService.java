package com.college.erp.attendance.service;

import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.dto.LectureRequest;
import com.college.erp.attendance.dto.LectureResponse;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import com.college.erp.security.AppUserDetails;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lecture scheduling and scoped reading.
 *
 * <p>Visibility is decided here, not in the controller: faculty are pinned to their own lectures and
 * students to the section of their active enrollment, so a query parameter can never widen the
 * result set for those roles.
 */
@Service
@Transactional(readOnly = true)
public class LectureService {

    private static final Set<String> SORTABLE = Set.of("sessionDate", "startTime", "createdAt");
    private static final Sort DEFAULT_SORT =
            Sort.by("sessionDate").descending().and(Sort.by("startTime").descending());

    private final LectureSessionRepository lectureSessionRepository;
    private final SubjectRepository subjectRepository;
    private final SectionRepository sectionRepository;
    private final UserAccountRepository userAccountRepository;
    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;
    private final StudentContext studentContext;
    private final AuditRecorder auditRecorder;

    public LectureService(
            LectureSessionRepository lectureSessionRepository,
            SubjectRepository subjectRepository,
            SectionRepository sectionRepository,
            UserAccountRepository userAccountRepository,
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository,
            StudentContext studentContext,
            AuditRecorder auditRecorder) {
        this.lectureSessionRepository = lectureSessionRepository;
        this.subjectRepository = subjectRepository;
        this.sectionRepository = sectionRepository;
        this.userAccountRepository = userAccountRepository;
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
        this.studentContext = studentContext;
        this.auditRecorder = auditRecorder;
    }

    public PageResponse<LectureResponse> list(
            int page,
            int size,
            String sort,
            String search,
            LocalDate from,
            LocalDate to,
            Long sectionId,
            Long subjectId,
            Long facultyUserId,
            AppUserDetails principal) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, DEFAULT_SORT, SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        ListScope scope = resolveScope(facultyUserId, sectionId, principal);
        final Long facultyFilter = scope.facultyUserId();
        final Long sectionFilter = scope.sectionId();
        Specification<LectureSession> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("subject").get("code")), like),
                        cb.like(cb.lower(root.get("subject").get("name")), like),
                        cb.like(cb.lower(root.get("room")), like),
                        cb.like(cb.lower(root.get("faculty").get("fullName")), like)));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("sessionDate"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("sessionDate"), to));
            }
            if (sectionFilter != null) {
                predicates.add(cb.equal(root.get("section").get("id"), sectionFilter));
            }
            if (subjectId != null) {
                predicates.add(cb.equal(root.get("subject").get("id"), subjectId));
            }
            if (facultyFilter != null) {
                predicates.add(cb.equal(root.get("faculty").get("id"), facultyFilter));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<LectureSession> result = lectureSessionRepository.findAll(specification, pageable);
        return PageResponse.from(result, LectureResponse::from);
    }

    public LectureResponse get(Long id, AppUserDetails principal) {
        LectureSession lecture = require(id);
        authoriseRead(lecture, principal);
        return LectureResponse.from(lecture);
    }

    @Transactional
    public LectureResponse create(LectureRequest request, Long actorId) {
        Subject subject = subjectRepository.findById(request.subjectId())
                .orElseThrow(() -> new ResourceNotFoundException("Subject", request.subjectId()));
        if (!subject.isActive()) {
            throw new BusinessRuleException(
                    "Subject " + subject.getCode() + " is inactive and cannot be scheduled.");
        }
        Section section = sectionRepository.findById(request.sectionId())
                .orElseThrow(() -> new ResourceNotFoundException("Section", request.sectionId()));
        if (!section.isActive()) {
            throw new BusinessRuleException(
                    "Section " + section.getName() + " is inactive and cannot be scheduled.");
        }
        UserAccount faculty = userAccountRepository.findById(request.facultyUserId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Faculty account", request.facultyUserId()));
        if (!faculty.isActive() || !RoleCode.FACULTY.name().equals(faculty.getRole().getCode())) {
            throw new InvalidRequestException(
                    "Account " + faculty.getUsername() + " is not an active faculty account.");
        }
        Long academicYearId = section.getBatch().getAcademicYear().getId();
        if (!facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndSectionIdAndAcademicYearIdAndActiveTrue(
                        faculty.getId(), subject.getId(), section.getId(), academicYearId)) {
            throw new BusinessRuleException(
                    "Faculty " + faculty.getFullName() + " is not allocated to " + subject.getCode()
                            + " in section " + section.getName() + " for academic year "
                            + section.getBatch().getAcademicYear().getCode() + ".");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            throw new InvalidRequestException("The end time must be after the start time.");
        }
        String room = request.room().trim();
        if (room.isEmpty()) {
            throw new InvalidRequestException("A room is required.");
        }
        if (lectureSessionRepository.existsBySectionIdAndSessionDateAndStartTime(
                section.getId(), request.sessionDate(), request.startTime())) {
            throw new ConflictException("Section " + section.getName()
                    + " already has a lecture starting at " + request.startTime() + " on "
                    + request.sessionDate() + ".");
        }
        if (lectureSessionRepository.existsByFacultyIdAndSessionDateAndStartTime(
                faculty.getId(), request.sessionDate(), request.startTime())) {
            throw new ConflictException("Faculty " + faculty.getFullName()
                    + " already has a lecture starting at " + request.startTime() + " on "
                    + request.sessionDate() + ".");
        }

        LectureSession lecture = new LectureSession();
        lecture.setSubject(subject);
        lecture.setSection(section);
        lecture.setFaculty(faculty);
        lecture.setSessionDate(request.sessionDate());
        lecture.setStartTime(request.startTime());
        lecture.setEndTime(request.endTime());
        lecture.setRoom(room);
        LectureSession saved = lectureSessionRepository.save(lecture);

        auditRecorder.record(
                actorId,
                "LECTURE_CREATED",
                "LECTURE_SESSION",
                saved.getId(),
                "Scheduled " + subject.getCode() + " for section " + section.getName() + " on "
                        + request.sessionDate() + " " + request.startTime() + "-" + request.endTime()
                        + " in room " + room + " with " + faculty.getFullName() + ".");
        return LectureResponse.from(saved);
    }

    /** Loads a lecture or fails with 404; also the entry point for the attendance service. */
    public LectureSession require(Long id) {
        return lectureSessionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Lecture session", id));
    }

    /**
     * Takes a row lock on the lecture for the caller's transaction. Marking acquires it before
     * checking "already marked", so two concurrent markings of the same lecture serialise and the
     * second one gets the intended 409 instead of racing into the unique constraint.
     *
     * <p>Mandatory: a {@code SELECT ... FOR UPDATE} issued inside a read-only transaction would
     * fail on PostgreSQL, so this must never be reachable from a read path.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockForMarking(LectureSession lecture) {
        lectureSessionRepository.findByIdForUpdate(lecture.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Lecture session", lecture.getId()));
    }

    /**
     * Narrowing applied before the query is built. Faculty and students cannot widen their own
     * scope by sending another id; admin and the timetable coordinator keep the requested filters.
     */
    public ListScope resolveScope(
            Long requestedFacultyId, Long requestedSectionId, AppUserDetails principal) {
        if (isFaculty(principal)) {
            return new ListScope(principal.getId(), requestedSectionId);
        }
        if (isStudent(principal)) {
            return new ListScope(
                    requestedFacultyId, studentContext.requireActiveSectionId(principal.getId()));
        }
        if (isOversight(principal)) {
            return new ListScope(requestedFacultyId, requestedSectionId);
        }
        throw new ForbiddenOperationException("This role cannot read lecture sessions.");
    }

    /** Effective faculty and section filters for one list request. */
    public record ListScope(Long facultyUserId, Long sectionId) {
    }

    private void authoriseRead(LectureSession lecture, AppUserDetails principal) {
        if (isOversight(principal)) {
            return;
        }
        if (isFaculty(principal)) {
            if (!lecture.getFaculty().getId().equals(principal.getId())) {
                throw new ForbiddenOperationException(
                        "You are not the faculty member assigned to this lecture.");
            }
            return;
        }
        if (isStudent(principal)) {
            Long sectionId = studentContext.requireActiveSectionId(principal.getId());
            if (!sectionId.equals(lecture.getSection().getId())) {
                throw new ForbiddenOperationException(
                        "This lecture belongs to a different section.");
            }
            return;
        }
        throw new ForbiddenOperationException("This role cannot read lecture sessions.");
    }

    static boolean isFaculty(AppUserDetails principal) {
        return RoleCode.FACULTY.name().equals(principal.getRoleCode());
    }

    static boolean isStudent(AppUserDetails principal) {
        return RoleCode.STUDENT.name().equals(principal.getRoleCode());
    }

    static boolean isOversight(AppUserDetails principal) {
        return RoleCode.SUPER_ADMIN.name().equals(principal.getRoleCode())
                || RoleCode.TIMETABLE_COORDINATOR.name().equals(principal.getRoleCode());
    }
}
