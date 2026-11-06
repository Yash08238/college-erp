package com.college.erp.academic.service;

import com.college.erp.academic.domain.Department;
import com.college.erp.academic.dto.DepartmentRequest;
import com.college.erp.academic.dto.DepartmentResponse;
import com.college.erp.academic.repository.DepartmentRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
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
public class DepartmentService {

    private static final Set<String> SORTABLE = Set.of("code", "name", "createdAt");

    private final DepartmentRepository departmentRepository;
    private final ProgramRepository programRepository;

    public DepartmentService(DepartmentRepository departmentRepository, ProgramRepository programRepository) {
        this.departmentRepository = departmentRepository;
        this.programRepository = programRepository;
    }

    public PageResponse<DepartmentResponse> list(
            int page, int size, String sort, String search, Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("name").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Department> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("code")), like),
                        cb.like(cb.lower(root.get("name")), like),
                        cb.like(cb.lower(root.get("description")), like)));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Department> result = departmentRepository.findAll(specification, pageable);
        return PageResponse.from(result, DepartmentResponse::from);
    }

    public DepartmentResponse get(Long id) {
        return DepartmentResponse.from(require(id));
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        if (departmentRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Department code '" + code + "' already exists");
        }
        if (departmentRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Department name '" + name + "' already exists");
        }

        Department department = new Department();
        department.setCode(code);
        department.setName(name);
        department.setDescription(trimToNull(request.description()));
        department.setActive(request.active() == null || request.active());
        return DepartmentResponse.from(departmentRepository.save(department));
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentRequest request) {
        Department department = require(id);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        if (departmentRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new ConflictException("Department code '" + code + "' already exists");
        }
        if (departmentRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("Department name '" + name + "' already exists");
        }

        department.setCode(code);
        department.setName(name);
        department.setDescription(trimToNull(request.description()));
        if (request.active() != null) {
            department.setActive(request.active());
        }
        return DepartmentResponse.from(department);
    }

    @Transactional
    public DepartmentResponse updateStatus(Long id, boolean active) {
        Department department = require(id);
        department.setActive(active);
        return DepartmentResponse.from(department);
    }

    @Transactional
    public void delete(Long id) {
        Department department = require(id);
        if (programRepository.existsByDepartmentId(id)) {
            throw new BusinessRuleException(
                    "Department '" + department.getCode() + "' still has programs; deactivate it instead");
        }
        departmentRepository.delete(department);
    }

    private Department require(Long id) {
        return departmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Department", id));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
