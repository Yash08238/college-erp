package com.college.erp.admission.service;

import com.college.erp.admission.domain.AdmissionApplication;
import com.college.erp.admission.domain.AdmissionDocument;
import com.college.erp.admission.dto.DocumentRequest;
import com.college.erp.admission.dto.DocumentResponse;
import com.college.erp.admission.dto.DocumentVerifyRequest;
import com.college.erp.admission.repository.AdmissionApplicationRepository;
import com.college.erp.admission.repository.AdmissionDocumentRepository;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Document checklist management for applications that have not been decided yet. */
@Service
@Transactional(readOnly = true)
public class DocumentService {

    private final AdmissionDocumentRepository documentRepository;
    private final AdmissionApplicationRepository applicationRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditRecorder auditRecorder;

    public DocumentService(
            AdmissionDocumentRepository documentRepository,
            AdmissionApplicationRepository applicationRepository,
            UserAccountRepository userAccountRepository,
            AuditRecorder auditRecorder) {
        this.documentRepository = documentRepository;
        this.applicationRepository = applicationRepository;
        this.userAccountRepository = userAccountRepository;
        this.auditRecorder = auditRecorder;
    }

    public List<DocumentResponse> list(Long applicationId) {
        requireApplication(applicationId);
        return documentRepository.findByApplicationId(applicationId).stream()
                .map(DocumentResponse::from)
                .toList();
    }

    @Transactional
    public DocumentResponse add(Long applicationId, DocumentRequest request, Long actorId) {
        AdmissionApplication application = requireOpenApplication(applicationId);
        if (documentRepository.existsByApplicationIdAndDocumentType(applicationId, request.documentType())) {
            throw new ConflictException("Document type '" + request.documentType()
                    + "' is already on the checklist of application " + application.getApplicationNumber());
        }

        AdmissionDocument document = new AdmissionDocument();
        document.setApplication(application);
        document.setDocumentType(request.documentType());
        document.setFileReference(request.fileReference().trim());
        document.setRemarks(request.remarks());
        document.setVerified(false);
        AdmissionDocument saved = documentRepository.save(document);

        auditRecorder.record(actorId, "ADMISSION_DOCUMENT_ADDED", "ADMISSION_DOCUMENT", saved.getId(),
                "type=" + request.documentType() + " application=" + application.getApplicationNumber());
        return DocumentResponse.from(saved);
    }

    @Transactional
    public DocumentResponse verify(
            Long applicationId, Long documentId, DocumentVerifyRequest request, Long actorId) {
        requireOpenApplication(applicationId);
        AdmissionDocument document = requireDocument(applicationId, documentId);

        document.setVerified(request.verified());
        if (request.verified()) {
            document.setVerifiedBy(actorAccount(actorId));
            document.setVerifiedAt(Instant.now());
            auditRecorder.record(actorId, "ADMISSION_DOCUMENT_VERIFIED", "ADMISSION_DOCUMENT",
                    document.getId(), "application=" + applicationId);
        } else {
            document.setVerifiedBy(null);
            document.setVerifiedAt(null);
            auditRecorder.record(actorId, "ADMISSION_DOCUMENT_UNVERIFIED", "ADMISSION_DOCUMENT",
                    document.getId(), "application=" + applicationId);
        }
        return DocumentResponse.from(document);
    }

    private UserAccount actorAccount(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", actorId));
    }

    private AdmissionDocument requireDocument(Long applicationId, Long documentId) {
        AdmissionDocument document = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Admission document", documentId));
        if (!document.getApplication().getId().equals(applicationId)) {
            throw new ResourceNotFoundException("Admission document", documentId);
        }
        return document;
    }

    private AdmissionApplication requireApplication(Long applicationId) {
        return applicationRepository.findById(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException("Admission application", applicationId));
    }

    private AdmissionApplication requireOpenApplication(Long applicationId) {
        AdmissionApplication application = requireApplication(applicationId);
        if (application.getStatus().isDecided()) {
            throw new BusinessRuleException(
                    "Application " + application.getApplicationNumber()
                            + " is already decided; its checklist can no longer change");
        }
        return application;
    }
}
