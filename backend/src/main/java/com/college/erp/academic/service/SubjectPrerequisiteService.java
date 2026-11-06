package com.college.erp.academic.service;

import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.domain.SubjectPrerequisite;
import com.college.erp.academic.dto.SubjectPrerequisiteRequest;
import com.college.erp.academic.dto.SubjectPrerequisiteResponse;
import com.college.erp.academic.repository.SubjectPrerequisiteRepository;
import com.college.erp.academic.repository.SubjectRepository;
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

/**
 * Prerequisite links. Phase 1 stores and validates the link only; the eligibility rules that read
 * it land with admission.
 */
@Service
@Transactional(readOnly = true)
public class SubjectPrerequisiteService {

    private static final Set<String> SORTABLE = Set.of("createdAt");

    private final SubjectPrerequisiteRepository subjectPrerequisiteRepository;
    private final SubjectRepository subjectRepository;

    public SubjectPrerequisiteService(
            SubjectPrerequisiteRepository subjectPrerequisiteRepository,
            SubjectRepository subjectRepository) {
        this.subjectPrerequisiteRepository = subjectPrerequisiteRepository;
        this.subjectRepository = subjectRepository;
    }

    public PageResponse<SubjectPrerequisiteResponse> list(
            int page,
            int size,
            String sort,
            String search,
            Long subjectId,
            Long prerequisiteSubjectId) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, Sort.by("createdAt").descending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        Specification<SubjectPrerequisite> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("subject").get("code")), like),
                        cb.like(cb.lower(root.get("subject").get("name")), like),
                        cb.like(cb.lower(root.get("prerequisiteSubject").get("code")), like),
                        cb.like(cb.lower(root.get("prerequisiteSubject").get("name")), like)));
            }
            if (subjectId != null) {
                predicates.add(cb.equal(root.get("subject").get("id"), subjectId));
            }
            if (prerequisiteSubjectId != null) {
                predicates.add(cb.equal(root.get("prerequisiteSubject").get("id"), prerequisiteSubjectId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<SubjectPrerequisite> result =
                subjectPrerequisiteRepository.findAll(specification, pageable);
        return PageResponse.from(result, SubjectPrerequisiteResponse::from);
    }

    public SubjectPrerequisiteResponse get(Long id) {
        return SubjectPrerequisiteResponse.from(require(id));
    }

    @Transactional
    public SubjectPrerequisiteResponse create(SubjectPrerequisiteRequest request) {
        Subject subject = requireSubject(request.subjectId());
        Subject prerequisiteSubject = requireSubject(request.prerequisiteSubjectId());
        if (subject.getId().equals(prerequisiteSubject.getId())) {
            throw new InvalidRequestException("A subject cannot be its own prerequisite");
        }
        if (subjectPrerequisiteRepository.existsBySubjectIdAndPrerequisiteSubjectId(
                subject.getId(), prerequisiteSubject.getId())) {
            throw new ConflictException("Subject '" + subject.getCode()
                    + "' already lists '" + prerequisiteSubject.getCode() + "' as a prerequisite");
        }

        SubjectPrerequisite prerequisite = new SubjectPrerequisite();
        prerequisite.setSubject(subject);
        prerequisite.setPrerequisiteSubject(prerequisiteSubject);
        return SubjectPrerequisiteResponse.from(subjectPrerequisiteRepository.save(prerequisite));
    }

    @Transactional
    public void delete(Long id) {
        subjectPrerequisiteRepository.delete(require(id));
    }

    private SubjectPrerequisite require(Long id) {
        return subjectPrerequisiteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Subject prerequisite", id));
    }

    private Subject requireSubject(Long subjectId) {
        if (subjectId == null) {
            throw new InvalidRequestException("Subject is required");
        }
        return subjectRepository.findById(subjectId)
                .orElseThrow(() -> new ResourceNotFoundException("Subject", subjectId));
    }
}
