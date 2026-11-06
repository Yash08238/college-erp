package com.college.erp.academic.service;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.dto.AcademicYearRequest;
import com.college.erp.academic.dto.AcademicYearResponse;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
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
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AcademicYearService {

    private static final Set<String> SORTABLE = Set.of("code", "startDate", "endDate");

    private final AcademicYearRepository academicYearRepository;
    private final BatchRepository batchRepository;
    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    public AcademicYearService(
            AcademicYearRepository academicYearRepository,
            BatchRepository batchRepository,
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository) {
        this.academicYearRepository = academicYearRepository;
        this.batchRepository = batchRepository;
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
    }

    public PageResponse<AcademicYearResponse> list(
            int page, int size, String sort, String search, Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("startDate").descending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<AcademicYear> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("code")), like));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<AcademicYear> result = academicYearRepository.findAll(specification, pageable);
        return PageResponse.from(result, AcademicYearResponse::from);
    }

    public AcademicYearResponse get(Long id) {
        return AcademicYearResponse.from(require(id));
    }

    @Transactional
    public AcademicYearResponse create(AcademicYearRequest request) {
        String code = normaliseCode(request.code());
        LocalDate startDate = requireStartDate(request.startDate());
        LocalDate endDate = requireEndDate(request.endDate(), startDate);
        if (academicYearRepository.existsByCodeIgnoreCase(code)) {
            throw new ConflictException("Academic year code '" + code + "' already exists");
        }

        boolean current = Boolean.TRUE.equals(request.current());
        if (current) {
            academicYearRepository.clearCurrentFlag();
        }

        AcademicYear academicYear = new AcademicYear();
        academicYear.setCode(code);
        academicYear.setStartDate(startDate);
        academicYear.setEndDate(endDate);
        academicYear.setCurrent(current);
        academicYear.setActive(request.active() == null || request.active());
        return AcademicYearResponse.from(academicYearRepository.save(academicYear));
    }

    @Transactional
    public AcademicYearResponse update(Long id, AcademicYearRequest request) {
        AcademicYear academicYear = require(id);
        String code = normaliseCode(request.code());
        LocalDate startDate = requireStartDate(request.startDate());
        LocalDate endDate = requireEndDate(request.endDate(), startDate);
        if (academicYearRepository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new ConflictException("Academic year code '" + code + "' already exists");
        }

        academicYear.setCode(code);
        academicYear.setStartDate(startDate);
        academicYear.setEndDate(endDate);
        if (Boolean.TRUE.equals(request.current())) {
            academicYearRepository.clearCurrentFlagExcept(id);
            academicYear.setCurrent(true);
        } else if (Boolean.FALSE.equals(request.current())) {
            academicYear.setCurrent(false);
        }
        if (request.active() != null) {
            academicYear.setActive(request.active());
        }
        return AcademicYearResponse.from(academicYear);
    }

    /**
     * Marks (or unmarks) the current academic year. Turning the flag on first clears it on every
     * other row inside the same transaction, so the partial unique index can never be violated.
     */
    @Transactional
    public void updateCurrent(Long id, boolean current) {
        AcademicYear academicYear = require(id);
        if (current) {
            academicYearRepository.clearCurrentFlagExcept(id);
        }
        academicYear.setCurrent(current);
    }

    @Transactional
    public AcademicYearResponse updateStatus(Long id, boolean active) {
        AcademicYear academicYear = require(id);
        academicYear.setActive(active);
        return AcademicYearResponse.from(academicYear);
    }

    @Transactional
    public void delete(Long id) {
        AcademicYear academicYear = require(id);
        if (batchRepository.existsByAcademicYearId(id)
                || facultySubjectAssignmentRepository.existsByAcademicYearId(id)) {
            throw new BusinessRuleException(
                    "Academic year '" + academicYear.getCode()
                            + "' is still used by batches or faculty allocations; deactivate it instead");
        }
        academicYearRepository.delete(academicYear);
    }

    private AcademicYear require(Long id) {
        return academicYearRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Academic year", id));
    }

    private static String normaliseCode(String rawCode) {
        if (rawCode == null || rawCode.isBlank()) {
            throw new InvalidRequestException("Code is required");
        }
        return rawCode.trim().toUpperCase(Locale.ROOT);
    }

    private static LocalDate requireStartDate(LocalDate startDate) {
        if (startDate == null) {
            throw new InvalidRequestException("Start date is required");
        }
        return startDate;
    }

    private static LocalDate requireEndDate(LocalDate endDate, LocalDate startDate) {
        if (endDate == null) {
            throw new InvalidRequestException("End date is required");
        }
        if (!endDate.isAfter(startDate)) {
            throw new InvalidRequestException("End date must be after the start date");
        }
        return endDate;
    }
}
