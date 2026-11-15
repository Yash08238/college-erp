package com.college.erp.transfer;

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

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Notification;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.fee.port.TransferInvoiceIssuer;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.transfer.domain.TransferRequest;
import com.college.erp.transfer.domain.TransferStatus;
import com.college.erp.transfer.dto.TransferResponse;
import com.college.erp.transfer.repository.TransferRequestRepository;
import com.college.erp.transfer.service.TransferDecisionService;
import com.college.erp.transfer.service.TransferPrerequisitePolicy;
import com.college.erp.transfer.service.TransferRules;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Attacks the decision transaction: ordering, guards and zero side effects on failure. */
@ExtendWith(MockitoExtension.class)
class TransferDecisionServiceTest {

    private static final Long ACTOR_ID = 50L;

    @Mock
    private TransferRequestRepository transferRequestRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private BatchRepository batchRepository;
    @Mock
    private SectionRepository sectionRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private TransferPrerequisitePolicy prerequisitePolicy;
    @Mock
    private TransferInvoiceIssuer invoiceIssuer;
    @Mock
    private AuditRecorder auditRecorder;

    private TransferDecisionService decisionService;

    @BeforeEach
    void setUp() {
        TransferRules rules = new TransferRules(
                batchRepository, sectionRepository, enrollmentRepository, studentRepository,
                userAccountRepository, prerequisitePolicy);
        decisionService = new TransferDecisionService(
                transferRequestRepository, enrollmentRepository, batchRepository, sectionRepository,
                notificationRepository, rules, invoiceIssuer, auditRecorder);
    }

    @Test
    void approvalClosesTheOldEnrollmentAndCreatesTheNewOneInOneTransaction() {
        TransferRequest request = pendingRequest();
        Enrollment current = request.getFromEnrollment();
        stubPendingRequest(request);
        stubSeats(0L, 0L);
        when(enrollmentRepository.findActiveForUpdate(1L, EnrollmentStatus.ACTIVE))
                .thenReturn(Optional.of(current));
        when(enrollmentRepository.save(any(Enrollment.class))).thenAnswer(invocation -> {
            Enrollment created = invocation.getArgument(0);
            created.setId(77L);
            return created;
        });
        when(invoiceIssuer.issueTransferInvoice(any(), any(), any())).thenReturn("TSTUB-abc");
        when(userAccountRepository.findById(ACTOR_ID)).thenReturn(Optional.of(admin()));

        TransferResponse response = decisionService.approve(9L, ACTOR_ID);

        // The old row keeps its history and only gains a status plus an end date.
        assertThat(current.getStatus()).isEqualTo(EnrollmentStatus.CLOSED);
        assertThat(current.getEndDate()).isNotNull();

        ArgumentCaptor<Enrollment> created = ArgumentCaptor.forClass(Enrollment.class);
        verify(enrollmentRepository).save(created.capture());
        Enrollment newEnrollment = created.getValue();
        assertThat(newEnrollment.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        assertThat(newEnrollment.getBatch().getId()).isEqualTo(2L);
        assertThat(newEnrollment.getSection().getId()).isEqualTo(20L);
        assertThat(newEnrollment.getAcademicYear().getId()).isEqualTo(2L);
        assertThat(newEnrollment.getStudent().getId()).isEqualTo(1L);
        assertThat(newEnrollment.getEndDate()).isNull();

        // Hibernate inserts before it updates, so the closing update must be flushed first.
        InOrder order = inOrder(enrollmentRepository);
        order.verify(enrollmentRepository).saveAndFlush(current);
        order.verify(enrollmentRepository).save(any(Enrollment.class));

        assertThat(response.status()).isEqualTo(TransferStatus.APPROVED);
        assertThat(response.resultingEnrollmentId()).isEqualTo(77L);
        assertThat(response.invoiceStubRef()).isEqualTo("TSTUB-abc");
        assertThat(response.decidedById()).isEqualTo(ACTOR_ID);
        assertThat(request.getInvoiceStubRef()).isEqualTo("TSTUB-abc");

        verify(auditRecorder).record(eq(ACTOR_ID), eq("TRANSFER_APPROVED"),
                eq("TRANSFER_REQUEST"), eq(9L), any());
        verify(auditRecorder).record(eq(ACTOR_ID), eq("ENROLLMENT_CLOSED"),
                eq("ENROLLMENT"), eq(5L), any());
        verify(auditRecorder).record(eq(ACTOR_ID), eq("ENROLLMENT_CREATED"),
                eq("ENROLLMENT"), eq(77L), any());
        verify(auditRecorder).record(eq(ACTOR_ID), eq("TRANSFER_INVOICE_STUB_ISSUED"),
                eq("TRANSFER_REQUEST"), eq(9L), any());
        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    void aFullSectionStopsTheApprovalBeforeAnyEnrollmentIsTouched() {
        TransferRequest request = pendingRequest();
        stubPendingRequest(request);
        when(enrollmentRepository.countBySectionIdAndStatus(20L, EnrollmentStatus.ACTIVE))
                .thenReturn(60L);

        assertThatThrownBy(() -> decisionService.approve(9L, ACTOR_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no seats left");

        verify(enrollmentRepository, never()).saveAndFlush(any());
        verify(enrollmentRepository, never()).save(any());
        verifyNoInteractions(invoiceIssuer, auditRecorder, notificationRepository);
    }

    @Test
    void anUnmetPrerequisiteStopsTheApproval() {
        TransferRequest request = pendingRequest();
        Enrollment current = request.getFromEnrollment();
        stubPendingRequest(request);
        stubSeats(0L, 0L);
        when(enrollmentRepository.findActiveForUpdate(1L, EnrollmentStatus.ACTIVE))
                .thenReturn(Optional.of(current));
        doThrow(new BusinessRuleException("missing MA201"))
                .when(prerequisitePolicy).verify(
                        request.getStudent(), current.getBatch().getCourse(),
                        request.getToBatch().getCourse());

        assertThatThrownBy(() -> decisionService.approve(9L, ACTOR_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("MA201");

        assertThat(current.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        verify(enrollmentRepository, never()).saveAndFlush(any());
        verifyNoInteractions(invoiceIssuer, auditRecorder);
    }

    @Test
    void aSecondDecisionOnTheSameRequestIsRefused() {
        TransferRequest request = pendingRequest();
        request.setStatus(TransferStatus.APPROVED);
        when(transferRequestRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> decisionService.approve(9L, ACTOR_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already approved");

        verifyNoInteractions(batchRepository, sectionRepository, enrollmentRepository);
    }

    @Test
    void anEnrollmentThatChangedAfterSubmissionIsRefused() {
        TransferRequest request = pendingRequest();
        Enrollment replacement = activeEnrollment(request.getStudent());
        replacement.setId(6L);
        stubPendingRequest(request);
        stubSeats(0L, 0L);
        when(enrollmentRepository.findActiveForUpdate(1L, EnrollmentStatus.ACTIVE))
                .thenReturn(Optional.of(replacement));

        assertThatThrownBy(() -> decisionService.approve(9L, ACTOR_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("changed after this request");

        assertThat(replacement.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);
        verify(enrollmentRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectionStoresTheTrimmedReasonNotifiesAndAudits() {
        TransferRequest request = pendingRequest();
        when(transferRequestRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(request));
        when(userAccountRepository.findById(ACTOR_ID)).thenReturn(Optional.of(admin()));
        when(notificationRepository.save(any(Notification.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TransferResponse response =
                decisionService.reject(9L, "   Seats reserved for the new intake   ", ACTOR_ID);

        assertThat(request.getStatus()).isEqualTo(TransferStatus.REJECTED);
        assertThat(request.getDecisionReason()).isEqualTo("Seats reserved for the new intake");
        assertThat(response.status()).isEqualTo(TransferStatus.REJECTED);
        assertThat(request.getResultingEnrollment()).isNull();
        verify(auditRecorder).record(eq(ACTOR_ID), eq("TRANSFER_REJECTED"),
                eq("TRANSFER_REQUEST"), eq(9L), any());
        verify(notificationRepository).save(any(Notification.class));
        verifyNoInteractions(invoiceIssuer, enrollmentRepository);
    }

    @Test
    void aBlankRejectionReasonIsRefused() {
        TransferRequest request = pendingRequest();
        when(transferRequestRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(request));

        assertThatThrownBy(() -> decisionService.reject(9L, "   ", ACTOR_ID))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("reason is required");

        assertThat(request.getStatus()).isEqualTo(TransferStatus.PENDING);
        verifyNoInteractions(notificationRepository, auditRecorder);
    }

    @Test
    void unknownRequestYields404() {
        when(transferRequestRepository.findByIdForUpdate(1234L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> decisionService.approve(1234L, ACTOR_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    /* ------------------------------------------------------------ helpers */

    private void stubPendingRequest(TransferRequest request) {
        when(transferRequestRepository.findByIdForUpdate(9L)).thenReturn(Optional.of(request));
        when(batchRepository.findByIdForUpdate(2L))
                .thenReturn(Optional.of(request.getToBatch()));
        when(sectionRepository.findByIdForUpdate(20L))
                .thenReturn(Optional.of(request.getToSection()));
    }

    private void stubSeats(long sectionCount, long batchCount) {
        when(enrollmentRepository.countBySectionIdAndStatus(20L, EnrollmentStatus.ACTIVE))
                .thenReturn(sectionCount);
        when(enrollmentRepository.countByBatchIdAndStatus(2L, EnrollmentStatus.ACTIVE))
                .thenReturn(batchCount);
    }

    private TransferRequest pendingRequest() {
        Student student = student();
        TransferRequest request = new TransferRequest();
        request.setId(9L);
        request.setStudent(student);
        request.setFromEnrollment(activeEnrollment(student));
        Batch targetBatch = batch(2L, "Batch B", course(2L, "BSC-CS", "B.Sc Computer Science"),
                academicYear(2L, "2027-28"));
        request.setToBatch(targetBatch);
        request.setToSection(section(20L, targetBatch));
        request.setReason("Family relocation");
        request.setStatus(TransferStatus.PENDING);
        return request;
    }

    private Student student() {
        Student student = new Student();
        student.setId(1L);
        student.setFullName("Asha Rao");
        student.setEnrollmentNumber("STU-2026-000001");
        UserAccount account = new UserAccount();
        account.setId(70L);
        account.setUsername("asha");
        account.setFullName("Asha Rao");
        student.setUser(account);
        return student;
    }

    private UserAccount admin() {
        UserAccount account = new UserAccount();
        account.setId(ACTOR_ID);
        account.setUsername("admin");
        account.setFullName("Super Admin");
        return account;
    }

    private Enrollment activeEnrollment(Student student) {
        Course currentCourse = course(1L, "BSC", "B.Sc Computer Science");
        Batch currentBatch = batch(3L, "Batch A", currentCourse, academicYear(1L, "2026-27"));
        Section currentSection = section(4L, currentBatch);
        Enrollment enrollment = new Enrollment();
        enrollment.setId(5L);
        enrollment.setStudent(student);
        enrollment.setProgram(currentCourse.getProgram());
        enrollment.setBatch(currentBatch);
        enrollment.setSection(currentSection);
        enrollment.setAcademicYear(currentBatch.getAcademicYear());
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        return enrollment;
    }

    private Batch batch(Long id, String name, Course course, AcademicYear academicYear) {
        Batch batch = new Batch();
        batch.setId(id);
        batch.setName(name);
        batch.setCourse(course);
        batch.setAcademicYear(academicYear);
        batch.setSeatLimit(60);
        batch.setActive(true);
        return batch;
    }

    private Section section(Long id, Batch batch) {
        Section section = new Section();
        section.setId(id);
        section.setBatch(batch);
        section.setName("Section " + id);
        section.setSeatLimit(60);
        section.setActive(true);
        return section;
    }

    private Course course(Long id, String code, String name) {
        Program program = new Program();
        program.setId(1L);
        program.setCode("P1");
        program.setName("Program");
        Course course = new Course();
        course.setId(id);
        course.setCode(code);
        course.setName(name);
        course.setProgram(program);
        course.setSemesterCount(8);
        return course;
    }

    private AcademicYear academicYear(Long id, String code) {
        AcademicYear year = new AcademicYear();
        year.setId(id);
        year.setCode(code);
        return year;
    }
}
