package com.college.erp.admission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.admission.domain.AdmissionApplication;
import com.college.erp.admission.domain.AdmissionDocument;
import com.college.erp.admission.domain.ApplicationStatus;
import com.college.erp.admission.domain.DocumentType;
import com.college.erp.admission.dto.DocumentRequest;
import com.college.erp.admission.dto.DocumentResponse;
import com.college.erp.admission.dto.DocumentVerifyRequest;
import com.college.erp.admission.repository.AdmissionApplicationRepository;
import com.college.erp.admission.repository.AdmissionDocumentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.admission.service.DocumentService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {

    @Mock
    private AdmissionDocumentRepository documentRepository;

    @Mock
    private AdmissionApplicationRepository applicationRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private AuditRecorder auditRecorder;

    private DocumentService documentService;

    @BeforeEach
    void setUp() {
        documentService = new DocumentService(
                documentRepository, applicationRepository, userAccountRepository, auditRecorder);
    }

    @Test
    void addStoresTheChecklistItemAndAuditsIt() {
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(openApplication()));
        when(documentRepository.existsByApplicationIdAndDocumentType(1L, DocumentType.MARKSHEET))
                .thenReturn(false);
        when(documentRepository.save(any(AdmissionDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DocumentResponse response = documentService.add(
                1L,
                new DocumentRequest(DocumentType.MARKSHEET, " uploads/marksheet.pdf ", null),
                2L);

        assertThat(response.documentType()).isEqualTo(DocumentType.MARKSHEET);
        assertThat(response.fileReference()).isEqualTo("uploads/marksheet.pdf");
        assertThat(response.verified()).isFalse();
        verify(auditRecorder).record(
                eq(2L), eq("ADMISSION_DOCUMENT_ADDED"), eq("ADMISSION_DOCUMENT"), any(), any());
    }

    @Test
    void addRejectsADuplicateType() {
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(openApplication()));
        when(documentRepository.existsByApplicationIdAndDocumentType(1L, DocumentType.MARKSHEET))
                .thenReturn(true);

        assertThatThrownBy(() -> documentService.add(
                1L, new DocumentRequest(DocumentType.MARKSHEET, "x.pdf", null), 2L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already on the checklist");
    }

    @Test
    void changesRefuseAfterADecision() {
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(decidedApplication()));

        assertThatThrownBy(() -> documentService.add(
                1L, new DocumentRequest(DocumentType.MARKSHEET, "x.pdf", null), 2L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already decided");
        verify(documentRepository, never()).save(any(AdmissionDocument.class));
    }

    @Test
    void verifyStampsTheDecisionAndAuditsIt() {
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(openApplication()));
        AdmissionDocument document = document(DocumentType.MARKSHEET);
        when(documentRepository.findById(10L)).thenReturn(Optional.of(document));
        UserAccount officer = actor();
        when(userAccountRepository.findById(2L)).thenReturn(Optional.of(officer));

        DocumentResponse response = documentService.verify(
                1L, 10L, new DocumentVerifyRequest(true, "Looks fine"), 2L);

        assertThat(response.verified()).isTrue();
        assertThat(response.verifiedByName()).isEqualTo(officer.getFullName());
        assertThat(document.isVerified()).isTrue();
        assertThat(document.getVerifiedBy()).isSameAs(officer);
        assertThat(document.getVerifiedAt()).isNotNull();
        verify(auditRecorder).record(
                eq(2L), eq("ADMISSION_DOCUMENT_VERIFIED"), eq("ADMISSION_DOCUMENT"), eq(10L), any());
    }

    @Test
    void verifyRefusesADocumentFromAnotherApplication() {
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(openApplication()));
        AdmissionDocument document = document(DocumentType.MARKSHEET);
        AdmissionApplication other = new AdmissionApplication();
        other.setId(999L);
        document.setApplication(other);
        when(documentRepository.findById(10L)).thenReturn(Optional.of(document));

        assertThatThrownBy(() -> documentService.verify(
                1L, 10L, new DocumentVerifyRequest(true, null), 2L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Admission document");
    }

    @Test
    void unverifyClearsTheStampAndAuditsIt() {
        when(applicationRepository.findById(1L)).thenReturn(Optional.of(openApplication()));
        AdmissionDocument document = document(DocumentType.MARKSHEET);
        document.setVerified(true);
        document.setVerifiedBy(actor());
        document.setVerifiedAt(Instant.now());
        when(documentRepository.findById(10L)).thenReturn(Optional.of(document));

        documentService.verify(1L, 10L, new DocumentVerifyRequest(false, null), 2L);

        assertThat(document.isVerified()).isFalse();
        assertThat(document.getVerifiedBy()).isNull();
        assertThat(document.getVerifiedAt()).isNull();
        verify(auditRecorder).record(
                eq(2L), eq("ADMISSION_DOCUMENT_UNVERIFIED"), eq("ADMISSION_DOCUMENT"), eq(10L), any());
    }

    private UserAccount actor() {
        UserAccount user = new UserAccount();
        user.setId(2L);
        user.setUsername("officer");
        user.setFullName("Admission Officer");
        user.setEmail("officer@example.com");
        user.setPasswordHash("hash");
        return user;
    }

    private AdmissionApplication openApplication() {
        AdmissionApplication application = new AdmissionApplication();
        application.setId(1L);
        application.setApplicationNumber("ADM-2026-000001");
        application.setStatus(ApplicationStatus.SUBMITTED);
        return application;
    }

    private AdmissionApplication decidedApplication() {
        AdmissionApplication application = new AdmissionApplication();
        application.setId(1L);
        application.setApplicationNumber("ADM-2026-000001");
        application.setStatus(ApplicationStatus.APPROVED);
        return application;
    }

    private AdmissionDocument document(DocumentType type) {
        AdmissionDocument document = new AdmissionDocument();
        document.setId(10L);
        document.setApplication(openApplication());
        document.setDocumentType(type);
        document.setFileReference("uploads/x.pdf");
        return document;
    }
}
