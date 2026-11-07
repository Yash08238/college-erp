package com.college.erp.admission.service;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.admission.domain.AdmissionApplication;
import com.college.erp.admission.domain.ApplicationStatus;
import com.college.erp.admission.dto.ApplicationRequest;
import com.college.erp.admission.dto.ApplicationResponse;
import com.college.erp.admission.repository.AdmissionApplicationRepository;
import com.college.erp.admission.repository.SequenceDao;
import com.college.erp.common.api.PageResponse;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.query.PageRequests;
import com.college.erp.common.query.SortSanitizer;
import jakarta.persistence.criteria.Predicate;
import java.time.Year;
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

/** Application intake and screening; deciding the outcome lives in {@link DecisionService}. */
@Service
@Transactional(readOnly = true)
public class ApplicationService {

    private static final Set<String> SORTABLE =
            Set.of("applicationNumber", "fullName", "email", "createdAt");

    private final AdmissionApplicationRepository applicationRepository;
    private final AcademicYearRepository academicYearRepository;
    private final ProgramRepository programRepository;
    private final BatchRepository batchRepository;
    private final SectionRepository sectionRepository;
    private final SequenceDao sequenceDao;
    private final AuditRecorder auditRecorder;

    public ApplicationService(
            AdmissionApplicationRepository applicationRepository,
            AcademicYearRepository academicYearRepository,
            ProgramRepository programRepository,
            BatchRepository batchRepository,
            SectionRepository sectionRepository,
            SequenceDao sequenceDao,
            AuditRecorder auditRecorder) {
        this.applicationRepository = applicationRepository;
        this.academicYearRepository = academicYearRepository;
        this.programRepository = programRepository;
        this.batchRepository = batchRepository;
        this.sectionRepository = sectionRepository;
        this.sequenceDao = sequenceDao;
        this.auditRecorder = auditRecorder;
    }

    public PageResponse<ApplicationResponse> list(
            int page, int size, String sort, String search, String status,
            Long programId, Long academicYearId) {
        Sort resolvedSort =
                SortSanitizer.sanitize(sort, Sort.by("createdAt").descending(), SORTABLE);
        Pageable pageable = PageRequests.of(page, size, resolvedSort);

        ApplicationStatus statusFilter = parseStatus(status);
        Specification<AdmissionApplication> specification = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), like),
                        cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("applicationNumber")), like)));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            if (programId != null) {
                predicates.add(cb.equal(root.get("program").get("id"), programId));
            }
            if (academicYearId != null) {
                predicates.add(cb.equal(root.get("academicYear").get("id"), academicYearId));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<AdmissionApplication> result = applicationRepository.findAll(specification, pageable);
        return PageResponse.from(result, ApplicationResponse::from);
    }

    public ApplicationResponse get(Long id) {
        return ApplicationResponse.from(require(id));
    }

    @Transactional
    public ApplicationResponse create(ApplicationRequest request, Long actorId) {
        String email = requireEmail(request.email(), null);
        requireReferences(request);

        if (applicationRepository.existsByEmailIgnoreCaseAndStatusIn(
                email, ApplicationStatus.openStatuses())) {
            throw new ConflictException(
                    "An open application already exists for email '" + email + "'");
        }

        AdmissionApplication application = new AdmissionApplication();
        applyDetails(application, request, email);
        application.setApplicationNumber(generateApplicationNumber());
        application.setStatus(ApplicationStatus.SUBMITTED);
        AdmissionApplication saved = applicationRepository.save(application);

        auditRecorder.record(actorId, "ADMISSION_APPLICATION_SUBMITTED", "ADMISSION_APPLICATION",
                saved.getId(), "application=" + saved.getApplicationNumber() + " email=" + email);
        return ApplicationResponse.from(saved);
    }

    @Transactional
    public ApplicationResponse update(Long id, ApplicationRequest request, Long actorId) {
        AdmissionApplication application = require(id);
        if (application.getStatus().isDecided()) {
            throw new BusinessRuleException(
                    "Application " + application.getApplicationNumber()
                            + " is already decided and can no longer be edited");
        }
        String email = requireEmail(request.email(), id);
        requireReferences(request);

        if (applicationRepository.existsByEmailIgnoreCaseAndStatusIn(
                email, ApplicationStatus.openStatuses())
                && !application.getEmail().equalsIgnoreCase(email)) {
            throw new ConflictException(
                    "An open application already exists for email '" + email + "'");
        }
        applyDetails(application, request, email);

        auditRecorder.record(actorId, "ADMISSION_APPLICATION_UPDATED", "ADMISSION_APPLICATION",
                application.getId(), "application=" + application.getApplicationNumber());
        return ApplicationResponse.from(application);
    }

    @Transactional
    public ApplicationResponse markUnderReview(Long id, Long actorId) {
        AdmissionApplication application = require(id);
        if (application.getStatus().isDecided()) {
            throw new ConflictException("Application " + application.getApplicationNumber()
                    + " is already " + application.getStatus());
        }
        if (application.getStatus() == ApplicationStatus.UNDER_REVIEW) {
            throw new ConflictException(
                    "Application " + application.getApplicationNumber() + " is already under review");
        }
        application.setStatus(ApplicationStatus.UNDER_REVIEW);

        auditRecorder.record(actorId, "ADMISSION_APPLICATION_UNDER_REVIEW", "ADMISSION_APPLICATION",
                application.getId(), "application=" + application.getApplicationNumber());
        return ApplicationResponse.from(application);
    }

    private void requireReferences(ApplicationRequest request) {
        AcademicYear academicYear = academicYearRepository.findById(request.academicYearId())
                .orElseThrow(() -> new InvalidRequestException(
                        "Academic year " + request.academicYearId() + " does not exist"));
        if (!academicYear.isActive()) {
            throw new InvalidRequestException("Academic year " + request.academicYearId() + " is inactive");
        }
        Program program = programRepository.findById(request.programId())
                .orElseThrow(() -> new InvalidRequestException(
                        "Program " + request.programId() + " does not exist"));
        if (!program.isActive()) {
            throw new InvalidRequestException("Program " + request.programId() + " is inactive");
        }
        Batch batch = batchRepository.findById(request.batchId())
                .orElseThrow(() -> new InvalidRequestException(
                        "Batch " + request.batchId() + " does not exist"));
        if (!batch.isActive()) {
            throw new InvalidRequestException("Batch " + request.batchId() + " is inactive");
        }
        // The batch must sit inside the chosen program and academic year.
        if (!batch.getCourse().getProgram().getId().equals(program.getId())
                || !batch.getAcademicYear().getId().equals(academicYear.getId())) {
            throw new InvalidRequestException("Batch does not belong to the chosen program and academic year");
        }
        Section section = sectionRepository.findById(request.sectionId())
                .orElseThrow(() -> new InvalidRequestException(
                        "Section " + request.sectionId() + " does not exist"));
        if (!section.isActive()) {
            throw new InvalidRequestException("Section " + request.sectionId() + " is inactive");
        }
        // The section must sit inside the chosen batch.
        if (!section.getBatch().getId().equals(batch.getId())) {
            throw new InvalidRequestException("Section does not belong to the chosen batch");
        }
    }

    private void applyDetails(AdmissionApplication application, ApplicationRequest request, String email) {
        application.setFullName(request.fullName().trim());
        application.setEmail(email);
        application.setPhone(request.phone().trim());
        application.setDateOfBirth(request.dateOfBirth());
        String address = request.address() == null ? null : request.address().trim();
        application.setAddress(address == null || address.isEmpty() ? null : address);
        application.setAcademicYear(academicYearRepository.getReferenceById(request.academicYearId()));
        application.setProgram(programRepository.getReferenceById(request.programId()));
        application.setBatch(batchRepository.getReferenceById(request.batchId()));
        application.setSection(sectionRepository.getReferenceById(request.sectionId()));
    }

    private String requireEmail(String email, Long applicationId) {
        String normalised = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        if (normalised.isEmpty()) {
            throw new InvalidRequestException("Email is required");
        }
        return normalised;
    }

    private String generateApplicationNumber() {
        long number = sequenceDao.nextVal("admission_number_seq");
        return "ADM-" + Year.now().getValue() + "-" + String.format("%06d", number);
    }

    private ApplicationStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return ApplicationStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRequestException(
                    "Unknown application status '" + status + "'");
        }
    }

    private AdmissionApplication require(Long id) {
        return applicationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Admission application", id));
    }
}
