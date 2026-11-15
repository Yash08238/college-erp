package com.college.erp.transfer.service;

import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Notification;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.fee.port.TransferInvoiceIssuer;
import com.college.erp.transfer.domain.TransferRequest;
import com.college.erp.transfer.domain.TransferStatus;
import com.college.erp.transfer.dto.TransferResponse;
import com.college.erp.transfer.repository.TransferRequestRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The transfer decision.
 *
 * <p>Approval is ONE transaction: the old enrollment is closed, the new one is created, the
 * invoice reference is issued, the student is notified and the audit rows are written together.
 * Any failure rolls back all of it. Lock order is fixed — request → batch → section → enrollment —
 * so two decisions competing for the last seat serialise instead of overselling it, and a pair of
 * opposite-direction transfers cannot deadlock.
 */
@Service
public class TransferDecisionService {

    private final TransferRequestRepository transferRequestRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final BatchRepository batchRepository;
    private final SectionRepository sectionRepository;
    private final NotificationRepository notificationRepository;
    private final TransferRules transferRules;
    private final TransferInvoiceIssuer invoiceIssuer;
    private final AuditRecorder auditRecorder;

    public TransferDecisionService(
            TransferRequestRepository transferRequestRepository,
            EnrollmentRepository enrollmentRepository,
            BatchRepository batchRepository,
            SectionRepository sectionRepository,
            NotificationRepository notificationRepository,
            TransferRules transferRules,
            TransferInvoiceIssuer invoiceIssuer,
            AuditRecorder auditRecorder) {
        this.transferRequestRepository = transferRequestRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.batchRepository = batchRepository;
        this.sectionRepository = sectionRepository;
        this.notificationRepository = notificationRepository;
        this.transferRules = transferRules;
        this.invoiceIssuer = invoiceIssuer;
        this.auditRecorder = auditRecorder;
    }

    @Transactional
    public TransferResponse approve(Long requestId, Long actorId) {
        TransferRequest request = transferRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer request", requestId));
        transferRules.requirePending(request);

        // Lock order: request (above) → batch → section.
        Batch batch = batchRepository.findByIdForUpdate(request.getToBatch().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Batch", request.getToBatch().getId()));
        Section section = sectionRepository.findByIdForUpdate(request.getToSection().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Section", request.getToSection().getId()));
        if (!section.getBatch().getId().equals(batch.getId())) {
            throw new BusinessRuleException(
                    "The target section no longer belongs to the target batch");
        }
        if (!batch.isActive()) {
            throw new BusinessRuleException("Batch '" + batch.getName() + "' is inactive");
        }
        if (!section.isActive()) {
            throw new BusinessRuleException("Section '" + section.getName() + "' is inactive");
        }
        transferRules.requireSeats(batch, section);

        Student student = request.getStudent();
        Enrollment current = enrollmentRepository
                .findActiveForUpdate(student.getId(), EnrollmentStatus.ACTIVE)
                .orElseThrow(() -> new ConflictException(
                        "The student no longer has an active enrollment"));
        if (!current.getId().equals(request.getFromEnrollment().getId())) {
            throw new ConflictException(
                    "The student's active enrollment changed after this request was raised");
        }
        transferRules.requirePrerequisite(student, current, batch.getCourse());

        current.setStatus(EnrollmentStatus.CLOSED);
        current.setEndDate(LocalDate.now(ZoneOffset.UTC));
        // Hibernate flushes inserts before updates, so the closing UPDATE has to reach the
        // database first or uq_enrollments_active_per_student would reject the new ACTIVE row.
        enrollmentRepository.saveAndFlush(current);

        Enrollment created = new Enrollment();
        created.setStudent(student);
        created.setProgram(batch.getCourse().getProgram());
        created.setBatch(batch);
        created.setSection(section);
        created.setAcademicYear(batch.getAcademicYear());
        created.setStatus(EnrollmentStatus.ACTIVE);
        Enrollment savedEnrollment = enrollmentRepository.save(created);

        String invoiceReference = invoiceIssuer.issueTransferInvoice(
                student, batch.getCourse(), batch.getAcademicYear());

        request.setStatus(TransferStatus.APPROVED);
        request.setDecidedBy(transferRules.actorAccount(actorId));
        request.setDecidedAt(Instant.now());
        request.setResultingEnrollment(savedEnrollment);
        request.setInvoiceStubRef(invoiceReference);

        String details = "student=" + student.getEnrollmentNumber()
                + " fromSection=" + current.getSection().getName()
                + " toSection=" + section.getName();
        auditRecorder.record(actorId, "TRANSFER_APPROVED", "TRANSFER_REQUEST",
                request.getId(), details);
        auditRecorder.record(actorId, "ENROLLMENT_CLOSED", "ENROLLMENT",
                current.getId(), details);
        auditRecorder.record(actorId, "ENROLLMENT_CREATED", "ENROLLMENT",
                savedEnrollment.getId(), details + " enrollment=" + savedEnrollment.getId());
        auditRecorder.record(actorId, "TRANSFER_INVOICE_STUB_ISSUED", "TRANSFER_REQUEST",
                request.getId(), details + " reference=" + invoiceReference);

        Notification notification = new Notification();
        notification.setUser(student.getUser());
        notification.setTitle("Transfer approved");
        notification.setMessage("Your transfer to section '" + section.getName() + "' of '"
                + batch.getCourse().getName() + "' has been approved. Your previous enrollment is"
                + " closed and your new enrollment is active.");
        notificationRepository.save(notification);

        return TransferResponse.from(request);
    }

    @Transactional
    public TransferResponse reject(Long requestId, String reason, Long actorId) {
        TransferRequest request = transferRequestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer request", requestId));
        transferRules.requirePending(request);

        String trimmed = reason == null ? "" : reason.trim();
        if (trimmed.isEmpty()) {
            throw new InvalidRequestException("A rejection reason is required");
        }

        request.setStatus(TransferStatus.REJECTED);
        request.setDecisionReason(trimmed);
        request.setDecidedBy(transferRules.actorAccount(actorId));
        request.setDecidedAt(Instant.now());

        Section section = request.getToSection();
        Notification notification = new Notification();
        notification.setUser(request.getStudent().getUser());
        notification.setTitle("Transfer rejected");
        notification.setMessage("Your transfer request to section '" + section.getName()
                + "' was rejected: " + trimmed);
        notificationRepository.save(notification);

        auditRecorder.record(actorId, "TRANSFER_REJECTED", "TRANSFER_REQUEST", request.getId(),
                "student=" + request.getStudent().getEnrollmentNumber() + " reason=" + trimmed);
        return TransferResponse.from(request);
    }
}
