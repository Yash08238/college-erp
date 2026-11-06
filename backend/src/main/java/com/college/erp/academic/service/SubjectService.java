package com.college.erp.academic.service;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.dto.SubjectRequest;
import com.college.erp.academic.dto.SubjectResponse;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.SubjectPrerequisiteRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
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

@Service
@Transactional(readOnly = true)
public class SubjectService {

    private static final Set<String> SORTABLE =
            Set.of("code", "name", "credits", "semesterNumber", "createdAt");

    private final SubjectRepository subjectRepository;
    private final CourseRepository courseRepository;
    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;
    private final SubjectPrerequisiteRepository subjectPrerequisiteRepository;

    public SubjectService(
            SubjectRepository subjectRepository,
            CourseRepository courseRepository,
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository,
            SubjectPrerequisiteRepository subjectPrerequisiteRepository) {
        this.subjectRepository = subjectRepository;
        this.courseRepository = courseRepository;
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
        this.subjectPrerequisiteRepository = subjectPrerequisiteRepository;
    }

    public PageResponse<SubjectResponse> list(
            int page,
            int size,
            String sort,
            String search,
            Long courseId,
            Integer semesterNumber,
            Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("code").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Subject> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("name")), like)));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("course").get("id"), courseId));
            }
            if (semesterNumber != null) {
                predicates.add(cb.equal(root.get("semesterNumber"), semesterNumber));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Subject> result = subjectRepository.findAll(specification, pageable);
        return PageResponse.from(result, SubjectResponse::from);
    }

    public SubjectResponse get(Long id) {
        return SubjectResponse.from(require(id));
    }

    @Transactional
    public SubjectResponse create(SubjectRequest request) {
        Course course = requireCourse(request.courseId());
        String code = normaliseCode(request.code());
        String name = requireName(request.name());
        int credits = requireCredits(request.credits());
        int semesterNumber = requireSemesterNumber(request.semesterNumber());
        if (subjectRepository.existsByCourseIdAndCodeIgnoreCase(course.getId(), code)) {
            throw new ConflictException("Subject code '" + code + "' already exists in this course");
        }

        Subject subject = new Subject();
        subject.setCourse(course);
        subject.setCode(code);
        subject.setName(name);
        subject.setCredits(credits);
        subject.setSemesterNumber(semesterNumber);
        subject.setActive(request.active() == null || request.active());
        return SubjectResponse.from(subjectRepository.save(subject));
    }

    @Transactional
    public SubjectResponse update(Long id, SubjectRequest request) {
        Subject subject = require(id);
        Course course = requireCourse(request.courseId());
        String code = normaliseCode(request.code());
        String name = requireName(request.name());
        int credits = requireCredits(request.credits());
        int semesterNumber = requireSemesterNumber(request.semesterNumber());
        if (subjectRepository.existsByCourseIdAndCodeIgnoreCaseAndIdNot(course.getId(), code, id)) {
            throw new ConflictException("Subject code '" + code + "' already exists in this course");
        }

        subject.setCourse(course);
        subject.setCode(code);
        subject.setName(name);
        subject.setCredits(credits);
        subject.setSemesterNumber(semesterNumber);
        if (request.active() != null) {
            subject.setActive(request.active());
        }
        return SubjectResponse.from(subject);
    }

    @Transactional
    public SubjectResponse updateStatus(Long id, boolean active) {
        Subject subject = require(id);
        subject.setActive(active);
        return SubjectResponse.from(subject);
    }

    @Transactional
    public void delete(Long id) {
        Subject subject = require(id);
        boolean hasAssignments = facultySubjectAssignmentRepository.existsBySubjectId(id);
        boolean hasPrerequisiteLinks = subjectPrerequisiteRepository.existsBySubjectId(id)
                || subjectPrerequisiteRepository.existsByPrerequisiteSubjectId(id);
        if (hasAssignments || hasPrerequisiteLinks) {
            throw new BusinessRuleException("Subject '" + subject.getCode()
                    + "' still has faculty assignments or prerequisite links; deactivate it instead");
        }
        subjectRepository.delete(subject);
    }

    private Subject require(Long id) {
        return subjectRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", id));
    }

    private Course requireCourse(Long courseId) {
        if (courseId == null) {
            throw new InvalidRequestException("Course is required");
        }
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course", courseId));
    }

    private static String normaliseCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw new InvalidRequestException("Code is required");
        }
        return rawCode.trim().toUpperCase(Locale.ROOT);
    }

    private static String requireName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new InvalidRequestException("Name is required");
        }
        return rawName.trim();
    }

    private static int requireCredits(Integer credits) {
        if (credits == null) {
            throw new InvalidRequestException("Credits are required");
        }
        if (credits < 1 || credits > 20) {
            throw new InvalidRequestException("Credits must be between 1 and 20");
        }
        return credits;
    }

    private static int requireSemesterNumber(Integer semesterNumber) {
        if (semesterNumber == null) {
            throw new InvalidRequestException("Semester number is required");
        }
        if (semesterNumber <= 0) {
            throw new InvalidRequestException("Semester number must be greater than 0");
        }
        return semesterNumber;
    }
}
