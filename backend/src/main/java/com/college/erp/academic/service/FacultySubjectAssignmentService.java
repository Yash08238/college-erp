package com.college.erp.academic.service;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.FacultySubjectAssignment;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.dto.FacultySubjectAssignmentRequest;
import com.college.erp.academic.dto.FacultySubjectAssignmentResponse;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Faculty allocations. The account is loaded on every write so a non-faculty account can never be
 * allocated, even if the client sends one.
 */
@Service
@Transactional(readOnly = true)
public class FacultySubjectAssignmentService {

    private static final Set<String> SORTABLE = Set.of("active", "createdAt", "id");

    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;
    private final UserAccountRepository userAccountRepository;
    private final SubjectRepository subjectRepository;
    private final AcademicYearRepository academicYearRepository;
    private final SectionRepository sectionRepository;

    public FacultySubjectAssignmentService(
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository,
            UserAccountRepository userAccountRepository,
            SubjectRepository subjectRepository,
            AcademicYearRepository academicYearRepository,
            SectionRepository sectionRepository) {
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
        this.userAccountRepository = userAccountRepository;
        this.subjectRepository = subjectRepository;
        this.academicYearRepository = academicYearRepository;
        this.sectionRepository = sectionRepository;
    }

    public PageResponse<FacultySubjectAssignmentResponse> list(
            int page,
            int size,
            String sort,
            String search,
            Long facultyUserId,
            Long subjectId,
            Long academicYearId,
            Long sectionId,
            Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("createdAt").descending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<FacultySubjectAssignment> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("subject").get("code")), like),
                        cb.like(cb.lower(root.get("subject").get("name")), like),
                        cb.like(cb.lower(root.get("faculty").get("fullName")), like)));
            }
            if (facultyUserId != null) {
                predicates.add(cb.equal(root.get("faculty").get("id"), facultyUserId));
            }
            if (subjectId != null) {
                predicates.add(cb.equal(root.get("subject").get("id"), subjectId));
            }
            if (academicYearId != null) {
                predicates.add(cb.equal(root.get("academicYear").get("id"), academicYearId));
            }
            if (sectionId != null) {
                predicates.add(cb.equal(root.get("section").get("id"), sectionId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<FacultySubjectAssignment> result =
                facultySubjectAssignmentRepository.findAll(specification, pageable);
        return PageResponse.from(result, FacultySubjectAssignmentResponse::from);
    }

    public FacultySubjectAssignmentResponse get(Long id) {
        return FacultySubjectAssignmentResponse.from(require(id));
    }

    @Transactional
    public FacultySubjectAssignmentResponse create(FacultySubjectAssignmentRequest request) {
        UserAccount faculty = requireFaculty(request.facultyUserId());
        Subject subject = requireSubject(request.subjectId());
        AcademicYear academicYear = requireAcademicYear(request.academicYearId());
        Section section = requireSection(request.sectionId());
        if (facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndAcademicYearIdAndSectionId(
                        faculty.getId(), subject.getId(), academicYear.getId(), section.getId())) {
            throw new ConflictException(duplicateMessage(subject));
        }

        FacultySubjectAssignment assignment = new FacultySubjectAssignment();
        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setAcademicYear(academicYear);
        assignment.setSection(section);
        assignment.setActive(request.active() == null || request.active());
        return FacultySubjectAssignmentResponse.from(facultySubjectAssignmentRepository.save(assignment));
    }

    @Transactional
    public FacultySubjectAssignmentResponse update(Long id, FacultySubjectAssignmentRequest request) {
        FacultySubjectAssignment assignment = require(id);
        UserAccount faculty = requireFaculty(request.facultyUserId());
        Subject subject = requireSubject(request.subjectId());
        AcademicYear academicYear = requireAcademicYear(request.academicYearId());
        Section section = requireSection(request.sectionId());
        if (facultySubjectAssignmentRepository
                .existsByFacultyIdAndSubjectIdAndAcademicYearIdAndSectionIdAndIdNot(
                        faculty.getId(), subject.getId(), academicYear.getId(), section.getId(), id)) {
            throw new ConflictException(duplicateMessage(subject));
        }

        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setAcademicYear(academicYear);
        assignment.setSection(section);
        if (request.active() != null) {
            assignment.setActive(request.active());
        }
        return FacultySubjectAssignmentResponse.from(assignment);
    }

    @Transactional
    public FacultySubjectAssignmentResponse updateStatus(Long id, boolean active) {
        FacultySubjectAssignment assignment = require(id);
        assignment.setActive(active);
        return FacultySubjectAssignmentResponse.from(assignment);
    }

    @Transactional
    public void delete(Long id) {
        facultySubjectAssignmentRepository.delete(require(id));
    }

    private FacultySubjectAssignment require(Long id) {
        return facultySubjectAssignmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Faculty assignment", id));
    }

    private UserAccount requireFaculty(Long facultyUserId) {
        if (facultyUserId == null) {
            throw new InvalidRequestException("Faculty account is required");
        }
        UserAccount account = userAccountRepository.findById(facultyUserId)
                .orElseThrow(() -> new ResourceNotFoundException("User", facultyUserId));
        Role role = account.getRole();
        if (role == null || !RoleCode.FACULTY.name().equals(role.getCode())) {
            throw new BusinessRuleException("Assigned user must have the FACULTY role");
        }
        return account;
    }

    private Subject requireSubject(Long subjectId) {
        if (subjectId == null) {
            throw new InvalidRequestException("Subject is required");
        }
        return subjectRepository.findById(subjectId)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", subjectId));
    }

    private AcademicYear requireAcademicYear(Long academicYearId) {
        if (academicYearId == null) {
            throw new InvalidRequestException("Academic year is required");
        }
        return academicYearRepository.findById(academicYearId)
                .orElseThrow(() -> new ResourceNotFoundException("Academic year", academicYearId));
    }

    private Section requireSection(Long sectionId) {
        if (sectionId == null) {
            throw new InvalidRequestException("Section is required");
        }
        return sectionRepository.findById(sectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Section", sectionId));
    }

    private static String duplicateMessage(Subject subject) {
        return "This faculty member is already assigned to subject '" + subject.getCode()
                + "' for the selected section and academic year";
    }
}
