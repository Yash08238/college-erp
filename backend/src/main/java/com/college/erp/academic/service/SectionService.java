package com.college.erp.academic.service;

import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.dto.SectionRequest;
import com.college.erp.academic.dto.SectionResponse;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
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
public class SectionService {

    private static final Set<String> SORTABLE = Set.of("name", "seatLimit", "createdAt");

    private final SectionRepository sectionRepository;
    private final BatchRepository batchRepository;
    private final FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    public SectionService(
            SectionRepository sectionRepository,
            BatchRepository batchRepository,
            FacultySubjectAssignmentRepository facultySubjectAssignmentRepository) {
        this.sectionRepository = sectionRepository;
        this.batchRepository = batchRepository;
        this.facultySubjectAssignmentRepository = facultySubjectAssignmentRepository;
    }

    public PageResponse<SectionResponse> list(
            int page, int size, String sort, String search, Long batchId, Boolean active) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("name").ascending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<Section> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("name")), like));
            }
            if (batchId != null) {
                predicates.add(cb.equal(root.get("batch").get("id"), batchId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Section> result = sectionRepository.findAll(specification, pageable);
        return PageResponse.from(result, SectionResponse::from);
    }

    public SectionResponse get(Long id) {
        return SectionResponse.from(require(id));
    }

    @Transactional
    public SectionResponse create(SectionRequest request) {
        Batch batch = requireBatch(request.batchId());
        String name = requireName(request.name());
        int seatLimit = requireSeatLimit(request.seatLimit());
        if (sectionRepository.existsByBatchIdAndNameIgnoreCase(batch.getId(), name)) {
            throw new ConflictException("Section '" + name + "' already exists for this batch");
        }

        Section section = new Section();
        section.setBatch(batch);
        section.setName(name);
        section.setSeatLimit(seatLimit);
        section.setActive(request.active() == null || request.active());
        return SectionResponse.from(sectionRepository.save(section));
    }

    @Transactional
    public SectionResponse update(Long id, SectionRequest request) {
        Section section = require(id);
        Batch batch = requireBatch(request.batchId());
        String name = requireName(request.name());
        int seatLimit = requireSeatLimit(request.seatLimit());
        if (sectionRepository.existsByBatchIdAndNameIgnoreCaseAndIdNot(batch.getId(), name, id)) {
            throw new ConflictException("Section '" + name + "' already exists for this batch");
        }

        section.setBatch(batch);
        section.setName(name);
        section.setSeatLimit(seatLimit);
        if (request.active() != null) {
            section.setActive(request.active());
        }
        return SectionResponse.from(section);
    }

    @Transactional
    public SectionResponse updateStatus(Long id, boolean active) {
        Section section = require(id);
        section.setActive(active);
        return SectionResponse.from(section);
    }

    @Transactional
    public void delete(Long id) {
        Section section = require(id);
        if (facultySubjectAssignmentRepository.existsBySectionId(id)) {
            throw new BusinessRuleException("Section '" + section.getName()
                    + "' still has faculty assignments; deactivate it instead");
        }
        sectionRepository.delete(section);
    }

    private Section require(Long id) {
        return sectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Section", id));
    }

    private Batch requireBatch(Long batchId) {
        if (batchId == null) {
            throw new InvalidRequestException("Batch is required");
        }
        return batchRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch", batchId));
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
