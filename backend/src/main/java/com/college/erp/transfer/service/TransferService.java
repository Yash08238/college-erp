package com.college.erp.transfer.service;

import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.transfer.domain.TransferRequest;
import com.college.erp.transfer.domain.TransferStatus;
import com.college.erp.transfer.dto.TransferRequestInput;
import com.college.erp.transfer.dto.TransferResponse;
import com.college.erp.transfer.repository.TransferRequestRepository;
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

/** Transfer requests raised by students and read by the administration; deciding lives in
 * {@link TransferDecisionService}. */
@Service
@Transactional(readOnly = true)
public class TransferService {

    private static final Set<String> SORTABLE = Set.of("createdAt", "status", "id");
    private static final Sort DEFAULT_SORT =
            Sort.by("createdAt").descending().and(Sort.by("id").descending());

    private final TransferRequestRepository transferRequestRepository;
    private final TransferRules transferRules;
    private final AuditRecorder auditRecorder;

    public TransferService(
            TransferRequestRepository transferRequestRepository,
            TransferRules transferRules,
            AuditRecorder auditRecorder) {
        this.transferRequestRepository = transferRequestRepository;
        this.transferRules = transferRules;
        this.auditRecorder = auditRecorder;
    }

    /**
     * Eligibility, seats and prerequisites are checked here for fast feedback. The seat verdict
     * is provisional: only the decision consumes a seat and re-checks it under lock.
     */
    @Transactional
    public TransferResponse submit(TransferRequestInput input, Long actorId) {
        Student student = transferRules.requireStudent(actorId);
        Enrollment active = transferRules.requireActiveEnrollment(student);
        if (transferRequestRepository.existsByStudentIdAndStatus(
                student.getId(), TransferStatus.PENDING)) {
            throw new ConflictException(
                    "A transfer request is already pending for this student");
        }
        Batch batch = transferRules.requireTargetBatch(input.toBatchId());
        Section section = transferRules.requireTargetSection(batch, input.toSectionId());
        if (section.getId().equals(active.getSection().getId())) {
            throw new InvalidRequestException(
                    "The target section is already the student's current section");
        }
        transferRules.requireSeats(batch, section);
        transferRules.requirePrerequisite(student, active, batch.getCourse());

        TransferRequest request = new TransferRequest();
        request.setStudent(student);
        request.setFromEnrollment(active);
        request.setToBatch(batch);
        request.setToSection(section);
        request.setReason(input.reason().trim());
        request.setStatus(TransferStatus.PENDING);
        TransferRequest saved = transferRequestRepository.save(request);

        auditRecorder.record(actorId, "TRANSFER_REQUESTED", "TRANSFER_REQUEST", saved.getId(),
                "student=" + student.getEnrollmentNumber()
                        + " fromSection=" + active.getSection().getName()
                        + " toSection=" + section.getName());
        return TransferResponse.from(saved);
    }

    public PageResponse<TransferResponse> listMine(int page, int size, Long actorId) {
        Student student = transferRules.requireStudent(actorId);
        Pageable pageable = PageRequests.of(page, size,
                Sort.by("createdAt").descending().and(Sort.by("id").descending()));
        Page<TransferRequest> result =
                transferRequestRepository.findByStudentId(student.getId(), pageable);
        return PageResponse.from(result, TransferResponse::from);
    }

    public PageResponse<TransferResponse> listQueue(
            int page, int size, String sort, String search, String status) {
        Sort resolvedSort = SortSanitizer.sanitize(sort, DEFAULT_SORT, SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        TransferStatus statusFilter = parseStatus(status);
        Specification<TransferRequest> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("student").get("fullName")), like),
                        cb.like(cb.lower(root.get("student").get("enrollmentNumber")), like)));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<TransferRequest> result =
                transferRequestRepository.findAll(specification, pageable);
        return PageResponse.from(result, TransferResponse::from);
    }

    public TransferResponse get(Long id, Long actorId, String roleCode) {
        TransferRequest request = transferRequestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer request", id));
        if (!RoleCode.SUPER_ADMIN.name().equals(roleCode)) {
            Student student = transferRules.requireStudent(actorId);
            if (!request.getStudent().getId().equals(student.getId())) {
                throw new ForbiddenOperationException(
                        "This transfer request belongs to another student");
            }
        }
        return TransferResponse.from(request);
    }

    private TransferStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return TransferStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException("Unknown transfer status '" + status + "'");
        }
    }
}
