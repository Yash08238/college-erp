package com.college.erp.academic.service;

import com.college.erp.academic.domain.Department;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.dto.ProgramRequest;
import com.college.erp.academic.dto.ProgramResponse;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.DepartmentRepository;
import com.college.erp.academic.repository.ProgramRepository;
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
public class ProgramService {

    private static final Set<String> SORTABLE =
            Set.of("code", "name", "degreeLevel", "durationYears", "createdAt");
    private static final Set<String> DEGREE_LEVELS = Set.of("UG", "PG", "DIPLOMA", "CERTIFICATE");

    private final ProgramRepository programRepository;
    private final DepartmentRepository departmentRepository;
    private final CourseRepository courseRepository;

    public ProgramService(
            ProgramRepository programRepository,
            DepartmentRepository departmentRepository,
            CourseRepository courseRepository) {
        this.programRepository = programRepository;
        this.departmentRepository = departmentRepository;
        this.courseRepository = courseRepository;
    }

    public PageResponse<ProgramResponse> list(
            int page, int size, String sort, String search, Long departmentId, Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("name").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Program> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("name")), like)));
            }
            if (departmentId != null) {
                predicates.add(cb.equal(root.get("department").get("id"), departmentId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Program> result = programRepository.findAll(specification, pageable);
        return PageResponse.from(result, ProgramResponse::from);
    }

    public ProgramResponse get(Long id) {
        return ProgramResponse.from(require(id));
    }

    @Transactional
    public ProgramResponse create(ProgramRequest request) {
        Department department = requireDepartment(request.departmentId());
        String code = normaliseCode(request.code());
        String name = requireName(request.name());
        String degreeLevel = normaliseDegreeLevel(request.degreeLevel());
        int durationYears = requireDurationYears(request.durationYears());
        if (programRepository.existsByDepartmentIdAndCodeIgnoreCase(department.getId(), code)) {
            throw new ConflictException("Program code '" + code + "' already exists in this department");
        }

        Program program = new Program();
        program.setDepartment(department);
        program.setCode(code);
        program.setName(name);
        program.setDegreeLevel(degreeLevel);
        program.setDurationYears(durationYears);
        program.setActive(request.active() == null || request.active());
        return ProgramResponse.from(programRepository.save(program));
    }

    @Transactional
    public ProgramResponse update(Long id, ProgramRequest request) {
        Program program = require(id);
        Department department = requireDepartment(request.departmentId());
        String code = normaliseCode(request.code());
        String name = requireName(request.name());
        String degreeLevel = normaliseDegreeLevel(request.degreeLevel());
        int durationYears = requireDurationYears(request.durationYears());
        if (programRepository.existsByDepartmentIdAndCodeIgnoreCaseAndIdNot(department.getId(), code, id)) {
            throw new ConflictException("Program code '" + code + "' already exists in this department");
        }

        program.setDepartment(department);
        program.setCode(code);
        program.setName(name);
        program.setDegreeLevel(degreeLevel);
        program.setDurationYears(durationYears);
        if (request.active() != null) {
            program.setActive(request.active());
        }
        return ProgramResponse.from(program);
    }

    @Transactional
    public ProgramResponse updateStatus(Long id, boolean active) {
        Program program = require(id);
        program.setActive(active);
        return ProgramResponse.from(program);
    }

    @Transactional
    public void delete(Long id) {
        Program program = require(id);
        if (courseRepository.existsByProgramId(id)) {
            throw new BusinessRuleException(
                    "Program '" + program.getCode() + "' still has courses; deactivate it instead");
        }
        programRepository.delete(program);
    }

    private Program require(Long id) {
        return programRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Program", id));
    }

    private Department requireDepartment(Long departmentId) {
        if (departmentId == null) {
            throw new InvalidRequestException("Department is required");
        }
        return departmentRepository.findById(departmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Department", departmentId));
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

    private static String normaliseDegreeLevel(String rawDegreeLevel) {
        if (rawDegreeLevel == null || rawDegreeLevel.isBlank()) {
            throw new InvalidRequestException("Degree level is required");
        }
        String degreeLevel = rawDegreeLevel.trim().toUpperCase(Locale.ROOT);
        if (!DEGREE_LEVELS.contains(degreeLevel)) {
            throw new InvalidRequestException("Degree level must be one of UG, PG, DIPLOMA, CERTIFICATE");
        }
        return degreeLevel;
    }

    private static int requireDurationYears(Integer durationYears) {
        if (durationYears == null) {
            throw new InvalidRequestException("Duration in years is required");
        }
        if (durationYears < 1 || durationYears > 6) {
            throw new InvalidRequestException("Duration must be between 1 and 6 years");
        }
        return durationYears;
    }
}
