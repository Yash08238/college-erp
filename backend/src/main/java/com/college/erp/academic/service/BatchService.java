package com.college.erp.academic.service;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.dto.BatchRequest;
import com.college.erp.academic.dto.BatchResponse;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.SectionRepository;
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
public class BatchService {

    private static final Set<String> SORTABLE = Set.of("name", "seatLimit", "createdAt");

    private final BatchRepository batchRepository;
    private final CourseRepository courseRepository;
    private final AcademicYearRepository academicYearRepository;
    private final SectionRepository sectionRepository;

    public BatchService(
            BatchRepository batchRepository,
            CourseRepository courseRepository,
            AcademicYearRepository academicYearRepository,
            SectionRepository sectionRepository) {
        this.batchRepository = batchRepository;
        this.courseRepository = courseRepository;
        this.academicYearRepository = academicYearRepository;
        this.sectionRepository = sectionRepository;
    }

    public PageResponse<BatchResponse> list(
            int page,
            int size,
            String sort,
            String search,
            Long courseId,
            Long academicYearId,
            Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("name").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Batch> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("name")), like));
            }
            if (courseId != null) {
                predicates.add(cb.equal(root.get("course").get("id"), courseId));
            }
            if (academicYearId != null) {
                predicates.add(cb.equal(root.get("academicYear").get("id"), academicYearId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Batch> result = batchRepository.findAll(specification, pageable);
        return PageResponse.from(result, BatchResponse::from);
    }

    public BatchResponse get(Long id) {
        return BatchResponse.from(require(id));
    }

    @Transactional
    public BatchResponse create(BatchRequest request) {
        Course course = requireCourse(request.courseId());
        AcademicYear academicYear = requireAcademicYear(request.academicYearId());
        String name = requireName(request.name());
        int seatLimit = requireSeatLimit(request.seatLimit());
        if (batchRepository.existsByCourseIdAndAcademicYearIdAndNameIgnoreCase(
                course.getId(), academicYear.getId(), name)) {
            throw new ConflictException(
                    "Batch '" + name + "' already exists for this course and academic year");
        }

        Batch batch = new Batch();
        batch.setCourse(course);
        batch.setAcademicYear(academicYear);
        batch.setName(name);
        batch.setSeatLimit(seatLimit);
        batch.setActive(request.active() == null || request.active());
        return BatchResponse.from(batchRepository.save(batch));
    }

    @Transactional
    public BatchResponse update(Long id, BatchRequest request) {
        Batch batch = require(id);
        Course course = requireCourse(request.courseId());
        AcademicYear academicYear = requireAcademicYear(request.academicYearId());
        String name = requireName(request.name());
        int seatLimit = requireSeatLimit(request.seatLimit());
        if (batchRepository.existsByCourseIdAndAcademicYearIdAndNameIgnoreCaseAndIdNot(
                course.getId(), academicYear.getId(), name, id)) {
            throw new ConflictException(
                    "Batch '" + name + "' already exists for this course and academic year");
        }

        batch.setCourse(course);
        batch.setAcademicYear(academicYear);
        batch.setName(name);
        batch.setSeatLimit(seatLimit);
        if (request.active() != null) {
            batch.setActive(request.active());
        }
        return BatchResponse.from(batch);
    }

    @Transactional
    public BatchResponse updateStatus(Long id, boolean active) {
        Batch batch = require(id);
        batch.setActive(active);
        return BatchResponse.from(batch);
    }

    @Transactional
    public void delete(Long id) {
        Batch batch = require(id);
        if (sectionRepository.existsByBatchId(id)) {
            throw new BusinessRuleException(
                    "Batch '" + batch.getName() + "' still has sections; deactivate it instead");
        }
        batchRepository.delete(batch);
    }

    private Batch require(Long id) {
        return batchRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Batch", id));
    }

    private Course requireCourse(Long courseId) {
        if (courseId == null) {
            throw new InvalidRequestException("Course is required");
        }
        return courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course", courseId));
    }

    private AcademicYear requireAcademicYear(Long academicYearId) {
        if (academicYearId == null) {
            throw new InvalidRequestException("Academic year is required");
        }
        return academicYearRepository.findById(academicYearId)
                .orElseThrow(() -> new ResourceNotFoundException("Academic year", academicYearId));
    }

    private static String requireName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new InvalidRequestException("Name is required");
        }
        return rawName.trim();
    }

    private static int requireSeatLimit(Integer seatLimit) {
        if (seatLimit == null) {
            throw new InvalidRequestException("Seat limit is required");
        }
        if (seatLimit <= 0) {
            throw new InvalidRequestException("Seat limit must be greater than 0");
        }
        return seatLimit;
    }
}
