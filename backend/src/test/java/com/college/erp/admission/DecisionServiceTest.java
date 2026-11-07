package com.college.erp.admission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.admission.domain.AdmissionApplication;
import com.college.erp.admission.domain.AdmissionDocument;
import com.college.erp.admission.domain.ApplicationStatus;
import com.college.erp.admission.domain.DocumentType;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Notification;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.dto.ApprovalResponse;
import com.college.erp.admission.repository.AdmissionApplicationRepository;
import com.college.erp.admission.repository.AdmissionDocumentRepository;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.repository.SequenceDao;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.admission.service.DecisionService;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.RoleRepository;
import com.college.erp.security.repository.UserAccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Attacks the approval transaction: ordering, guards, zero side effects on failure. */
@ExtendWith(MockitoExtension.class)
class DecisionServiceTest {

    private static final Long ACTOR_ID = 50L;

    @Mock
    private AdmissionApplicationRepository applicationRepository;

    @Mock
    private AdmissionDocumentRepository documentRepository;

    @Mock
    private EnrollmentRepository enrollmentRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private BatchRepository batchRepository;

    @Mock
    private StudentRepository studentRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private SequenceDao sequenceDao;

    @Mock
    private AuditRecorder auditRecorder;

    @Mock
    private PasswordEncoder passwordEncoder;

    private DecisionService decisionService;

    @BeforeEach
    void setUp() {
        decisionService = new DecisionService(
                applicationRepository,
                documentRepository,
                enrollmentRepository,
                sectionRepository,
                batchRepository,
                studentRepository,
                roleRepository,
                userAccountRepository,
                notificationRepository,
                sequenceDao,
                auditRecorder,
                passwordEncoder);
    }

    @Test
    void approvalCreatesAccountThenProfileThenEnrollmentThenAuditThenNotification() {
        AdmissionApplication application = openApplication();
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));
        stubEligibility(application);
        stubActor();

        Role role = new Role();
        role.setCode(RoleCode.STUDENT.name());
        role.setName("Student");
        when(roleRepository.findByCode(RoleCode.STUDENT.name()))
                .thenReturn(Optional.of(role));
        when(passwordEncoder.encode(any())).thenReturn("hashed-password");
        when(sequenceDao.nextVal("student_enrollment_seq")).thenReturn(21L);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            UserAccount account = invocation.getArgument(0);
            account.setId(70L);
            return account;
        });
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApprovalResponse response = decisionService.approve(1L, ACTOR_ID);

        assertThat(response.enrollmentNumber()).isEqualTo("STU-2026-000021");
        assertThat(response.username()).isEqualTo("applicant@example.com");
        assertThat(response.temporaryPassword()).hasSize(12);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.APPROVED);
        assertThat(application.getDecidedBy().getId()).isEqualTo(ACTOR_ID);

        InOrder order = inOrder(
                userAccountRepository, studentRepository, enrollmentRepository, auditRecorder,
                notificationRepository);
        order.verify(userAccountRepository).save(any(UserAccount.class));
        order.verify(studentRepository).save(any(Student.class));
        order.verify(enrollmentRepository).save(any(Enrollment.class));
        order.verify(auditRecorder).record(
                eq(ACTOR_ID), eq("ADMISSION_APPROVED"), eq("ADMISSION_APPLICATION"), eq(1L), any());
        order.verify(auditRecorder).record(
                eq(ACTOR_ID), eq("ENROLLMENT_CREATED"), eq("ENROLLMENT"), any(), any());
        order.verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    void seatFullInSectionStopsEverythingBeforeAnyRecordIsCreated() {
        AdmissionApplication application = openApplication();
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));
        stubVerifiedDocuments();
        Section section = section(30);
        when(sectionRepository.getReferenceById(4L)).thenReturn(section);
        when(enrollmentRepository.countBySectionIdAndStatus(4L, EnrollmentStatus.ACTIVE)).thenReturn(30L);

        assertThatThrownBy(() -> decisionService.approve(1L, ACTOR_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no seats left");

        verifyNoInteractions(userAccountRepository, studentRepository, notificationRepository,
                auditRecorder);
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
    }

    @Test
    void seatFullInBatchStopsEverythingEvenWhenSectionHasRoom() {
        AdmissionApplication application = openApplication();
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));
        stubVerifiedDocuments();
        Section section = section(30);
        when(sectionRepository.getReferenceById(4L)).thenReturn(section);
        when(enrollmentRepository.countBySectionIdAndStatus(4L, EnrollmentStatus.ACTIVE)).thenReturn(0L);
        when(batchRepository.getReferenceById(3L)).thenReturn(batch(50));
        when(enrollmentRepository.countByBatchIdAndStatus(3L, EnrollmentStatus.ACTIVE)).thenReturn(50L);

        assertThatThrownBy(() -> decisionService.approve(1L, ACTOR_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Batch 'Batch 2026' has no seats left");

        verifyNoInteractions(userAccountRepository, studentRepository, notificationRepository);
    }

    @Test
    void missingOrUnverifiedMandatoryDocumentsBlockApproval() {
        AdmissionApplication application = openApplication();
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));
        when(documentRepository.findByApplicationIdAndDocumentType(1L, DocumentType.MARKSHEET))
                .thenReturn(Optional.of(verifiedDocument(DocumentType.MARKSHEET)));
        when(documentRepository.findByApplicationIdAndDocumentType(1L, DocumentType.ID_PROOF))
                .thenReturn(Optional.of(unverifiedDocument(DocumentType.ID_PROOF)));
        when(documentRepository.findByApplicationIdAndDocumentType(1L, DocumentType.PHOTO))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> decisionService.approve(1L, ACTOR_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("checklist is not complete")
                .hasMessageContaining("ID_PROOF (unverified)")
                .hasMessageContaining("PHOTO (missing)");

        verifyNoInteractions(userAccountRepository, studentRepository, enrollmentRepository);
    }

    @Test
    void aSecondDecisionOnTheSameApplicationIsRefused() {
        AdmissionApplication application = openApplication();
        application.setStatus(ApplicationStatus.REJECTED);
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> decisionService.approve(1L, ACTOR_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already rejected");
        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void rejectionWritesTheReasonAndAnAuditRowOnly() {
        AdmissionApplication application = openApplication();
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));
        stubActor();

        decisionService.reject(1L, "   Duplicate application for the same applicant   ", ACTOR_ID);

        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(application.getDecisionReason())
                .isEqualTo("Duplicate application for the same applicant");
        assertThat(application.getDecidedBy().getId()).isEqualTo(ACTOR_ID);
        verify(auditRecorder).record(
                eq(ACTOR_ID), eq("ADMISSION_REJECTED"), eq("ADMISSION_APPLICATION"), eq(1L), any());
        verify(userAccountRepository, never()).save(any(UserAccount.class));
        verifyNoInteractions(notificationRepository, studentRepository);
    }

    @Test
    void aFailingNotificationInsertPropagatesAndLeavesTheStatusUntouched() {
        AdmissionApplication application = openApplication();
        when(applicationRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(application));
        stubEligibility(application);
        Role role = new Role();
        role.setCode(RoleCode.STUDENT.name());
        role.setName("Student");
        when(roleRepository.findByCode(RoleCode.STUDENT.name())).thenReturn(Optional.of(role));
        when(passwordEncoder.encode(any())).thenReturn("hashed-password");
        when(sequenceDao.nextVal("student_enrollment_seq")).thenReturn(5L);
        when(userAccountRepository.save(any(UserAccount.class))).thenAnswer(invocation -> {
            invocation.<UserAccount>getArgument(0).setId(70L);
            return invocation.getArgument(0);
        });
        when(studentRepository.save(any(Student.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new IllegalStateException("notifications unavailable"))
                .when(notificationRepository).save(any(Notification.class));

        assertThatThrownBy(() -> decisionService.approve(1L, ACTOR_ID))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("notifications unavailable");
        assertThat(application.getStatus()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
    }

    @Test
    void unknownApplicationYields404() {
        when(applicationRepository.findByIdForUpdate(1234L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> decisionService.approve(1234L, ACTOR_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    /* ------------------------------------------------------------ helpers */

    private void stubActor() {
        UserAccount actor = new UserAccount();
        actor.setId(ACTOR_ID);
        actor.setFullName("Officer");
        when(userAccountRepository.findById(ACTOR_ID)).thenReturn(Optional.of(actor));
    }

    private void stubEligibility(AdmissionApplication application) {
        stubVerifiedDocuments();
        Section section = section(30);
        when(sectionRepository.getReferenceById(4L)).thenReturn(section);
        when(batchRepository.getReferenceById(3L)).thenReturn(batch(50));
        when(enrollmentRepository.countBySectionIdAndStatus(4L, EnrollmentStatus.ACTIVE)).thenReturn(0L);
        when(enrollmentRepository.countByBatchIdAndStatus(3L, EnrollmentStatus.ACTIVE)).thenReturn(0L);
    }

    private void stubVerifiedDocuments() {
        when(documentRepository.findByApplicationIdAndDocumentType(eq(1L), any(DocumentType.class)))
                .thenAnswer(invocation ->
                        Optional.of(verifiedDocument(invocation.getArgument(1, DocumentType.class))));
    }

    private AdmissionApplication openApplication() {
        AdmissionApplication application = new AdmissionApplication();
        application.setId(1L);
        application.setApplicationNumber("ADM-2026-000001");
        application.setFullName("Test Applicant");
        application.setEmail("applicant@example.com");
        application.setStatus(ApplicationStatus.UNDER_REVIEW);
        application.setSection(section(30));
        application.setBatch(batch(50));
        return application;
    }

    private Section section(int seatLimit) {
        Section section = new Section();
        section.setId(4L);
        section.setName("Section A");
        section.setSeatLimit(seatLimit);
        return section;
    }

    private Batch batch(int seatLimit) {
        Batch batch = new Batch();
        batch.setId(3L);
        batch.setName("Batch 2026");
        batch.setSeatLimit(seatLimit);
        return batch;
    }

    private AdmissionDocument verifiedDocument(DocumentType type) {
        AdmissionDocument document = unverifiedDocument(type);
        document.setVerified(true);
        return document;
    }

    private AdmissionDocument unverifiedDocument(DocumentType type) {
        AdmissionDocument document = new AdmissionDocument();
        document.setId(10L);
        document.setDocumentType(type);
        return document;
    }
}
