package com.college.erp.academic.service;

import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.dto.CourseRequest;
import com.college.erp.academic.dto.CourseResponse;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.academic.repository.SemesterRepository;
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
public class CourseService {

    private static final Set<String> SORTABLE = Set.of("code", "name", "semesterCount", "createdAt");

    private final CourseRepository courseRepository;
    private final ProgramRepository programRepository;
    private final SemesterRepository semesterRepository;
    private final BatchRepository batchRepository;
    private final SubjectRepository subjectRepository;

    public CourseService(
            CourseRepository courseRepository,
            ProgramRepository programRepository,
            SemesterRepository semesterRepository,
            BatchRepository batchRepository,
            SubjectRepository subjectRepository) {
        this.courseRepository = courseRepository;
        this.programRepository = programRepository;
        this.semesterRepository = semesterRepository;
        this.batchRepository = batchRepository;
        this.subjectRepository = subjectRepository;
    }

    public PageResponse<CourseResponse> list(
            int page, int size, String sort, String search, Long programId, Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("name").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Course> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("name")), like)));
            }
            if (programId != null) {
                predicates.add(cb.equal(root.get("program").get("id"), programId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Course> result = courseRepository.findAll(specification, pageable);
        return PageResponse.from(result, CourseResponse::from);
    }

    public CourseResponse get(Long id) {
        return CourseResponse.from(require(id));
    }

    @Transactional
    public CourseResponse create(CourseRequest request) {
        Program program = requireProgram(request.programId());
        String code = normaliseCode(request.code());
        String name = requireName(request.name());
        int semesterCount = requireSemesterCount(request.semesterCount());
        if (courseRepository.existsByProgramIdAndCodeIgnoreCase(program.getId(), code)) {
            throw new ConflictException("Course code '" + code + "' already exists in this program");
        }

        Course course = new Course();
        course.setProgram(program);
        course.setCode(code);
        course.setName(name);
        course.setSemesterCount(semesterCount);
        course.setActive(request.active() == null || request.active());
        return CourseResponse.from(courseRepository.save(course));
    }

    @Transactional
    public CourseResponse update(Long id, CourseRequest request) {
        Course course = require(id);
        Program program = requireProgram(request.programId());
        String code = normaliseCode(request.code());
        String name = requireName(request.name());
        int semesterCount = requireSemesterCount(request.semesterCount());
        if (courseRepository.existsByProgramIdAndCodeIgnoreCaseAndIdNot(program.getId(), code, id)) {
            throw new ConflictException("Course code '" + code + "' already exists in this program");
        }

        course.setProgram(program);
        course.setCode(code);
        course.setName(name);
        course.setSemesterCount(semesterCount);
        if (request.active() != null) {
            course.setActive(request.active());
        }
        return CourseResponse.from(course);
    }

    @Transactional
    public CourseResponse updateStatus(Long id, boolean active) {
        Course course = require(id);
        course.setActive(active);
        return CourseResponse.from(course);
    }

    @Transactional
    public void delete(Long id) {
        Course course = require(id);
        if (semesterRepository.existsByCourseId(id)
                || batchRepository.existsByCourseId(id)
                || subjectRepository.existsByCourseId(id)) {
            throw new BusinessRuleException("Course '" + course.getCode()
                    + "' still has semesters, batches or subjects; deactivate it instead");
        }
        courseRepository.delete(course);
    }

    private Course require(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course", id));
    }

    private Program requireProgram(Long programId) {
        if (programId == null) {
            throw new InvalidRequestException("Program is required");
        }
        return programRepository.findById(programId)
                .orElseThrow(() -> new ResourceNotFoundException("Program", programId));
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

    private static int requireSemesterCount(Integer semesterCount) {
        if (semesterCount == null) {
            throw new InvalidRequestException("Semester count is required");
        }
        if (semesterCount < 1 || semesterCount > 16) {
            throw new InvalidRequestException("Semester count must be between 1 and 16");
        }
        return semesterCount;
    }
}
