package com.college.erp.academic.service;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Semester;
import com.college.erp.academic.dto.SemesterRequest;
import com.college.erp.academic.dto.SemesterResponse;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.SemesterRepository;
import com.college.erp.common.api.PageResponse;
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
public class SemesterService {

    private static final Set<String> SORTABLE = Set.of("number", "name", "createdAt");

    private final SemesterRepository semesterRepository;
    private final CourseRepository courseRepository;

    public SemesterService(SemesterRepository semesterRepository, CourseRepository courseRepository) {
        this.semesterRepository = semesterRepository;
        this.courseRepository = courseRepository;
    }

    public PageResponse<SemesterResponse> list(
            int page, int size, String sort, String search, Long courseId, Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("number").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Semester> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("name")), like));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("course").get("id"), courseId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Semester> result = semesterRepository.findAll(specification, pageable);
        return PageResponse.from(result, SemesterResponse::from);
    }

    public SemesterResponse get(Long id) {
        return SemesterResponse.from(require(id));
    }

    @Transactional
    public SemesterResponse create(SemesterRequest request) {
        Course course = requireCourse(request.courseId());
        int number = requireNumber(request.number());
        String name = requireName(request.name());
        if (semesterRepository.existsByCourseIdAndNumber(course.getId(), number)) {
            throw new ConflictException(
                    "Semester " + number + " already exists for this course");
        }

        Semester semester = new Semester();
        semester.setCourse(course);
        semester.setNumber(number);
        semester.setName(name);
        semester.setActive(request.active() == null || request.active());
        return SemesterResponse.from(semesterRepository.save(semester));
    }

    @Transactional
    public SemesterResponse update(Long id, SemesterRequest request) {
        Semester semester = require(id);
        Course course = requireCourse(request.courseId());
        int number = requireNumber(request.number());
        String name = requireName(request.name());
        if (semesterRepository.existsByCourseIdAndNumberAndIdNot(course.getId(), number, id)) {
            throw new ConflictException(
                    "Semester " + number + " already exists for this course");
        }

        semester.setCourse(course);
        semester.setNumber(number);
        semester.setName(name);
        if (request.active() != null) {
            semester.setActive(request.active());
        }
        return SemesterResponse.from(semester);
    }

    @Transactional
    public SemesterResponse updateStatus(Long id, boolean active) {
        Semester semester = require(id);
        semester.setActive(active);
        return SemesterResponse.from(semester);
    }

    /** Nothing references a semester in Phase 1: subjects belong to the course, not the term. */
    @Transactional
    public void delete(Long id) {
        semesterRepository.delete(require(id));
    }

    private Semester require(Long id) {
        return semesterRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Semester", id));
    }

    private Course requireCourse(Long courseId) {
        if (courseId == null) {
            throw new InvalidRequestException("Course is required");
        }
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course", courseId));
    }

    private static int requireNumber(Integer number) {
        if (number == null) {
            throw new InvalidRequestException("Semester number is required");
        }
        if (number <= 0) {
            throw new InvalidRequestException("Semester number must be greater than 0");
        }
        return number;
    }

    private static String requireName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new InvalidRequestException("Name is required");
        }
        return rawName.trim();
    }
}
