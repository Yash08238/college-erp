package com.college.erp.admission.service;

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
import com.college.erp.admission.domain.StudentStatus;
import com.college.erp.admission.dto.ApprovalResponse;
import com.college.erp.admission.repository.AdmissionApplicationRepository;
import com.college.erp.admission.repository.AdmissionDocumentRepository;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.repository.SequenceDao;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.RoleRepository;
import com.college.erp.security.repository.UserAccountRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admission decision. Approval is ONE transaction: login account, student profile,
 * active enrollment, audit rows and the decision notification are all written together,
 * and any failure rolls back every one of them. The application row is pessimistically
 * locked so two officers cannot race to approve the same application.
 */
@Service
public class DecisionService {

    /** Checklist items that must exist and be verified before approval. */
    static final List<DocumentType> MANDATORY_DOCUMENTS =
            List.of(DocumentType.MARKSHEET, DocumentType.ID_PROOF, DocumentType.PHOTO);

    private static final String ENROLLMENT_SEQUENCE = "student_enrollment_seq";
    private static final String TEMP_PASSWORD_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final int TEMP_PASSWORD_LENGTH = 12;

    private final AdmissionApplicationRepository applicationRepository;
    private final AdmissionDocumentRepository documentRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final SectionRepository sectionRepository;
    private final BatchRepository batchRepository;
    private final StudentRepository studentRepository;
    private final RoleRepository roleRepository;
    private final UserAccountRepository userAccountRepository;
    private final NotificationRepository notificationRepository;
    private final SequenceDao sequenceDao;
    private final AuditRecorder auditRecorder;
    private final PasswordEncoder passwordEncoder;

    public DecisionService(
            AdmissionApplicationRepository applicationRepository,
            AdmissionDocumentRepository documentRepository,
            EnrollmentRepository enrollmentRepository,
            SectionRepository sectionRepository,
            BatchRepository batchRepository,
            StudentRepository studentRepository,
            RoleRepository roleRepository,
            UserAccountRepository userAccountRepository,
            NotificationRepository notificationRepository,
            SequenceDao sequenceDao,
            AuditRecorder auditRecorder,
            PasswordEncoder passwordEncoder) {
        this.applicationRepository = applicationRepository;
        this.documentRepository = documentRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.sectionRepository = sectionRepository;
        this.batchRepository = batchRepository;
        this.studentRepository = studentRepository;
        this.roleRepository = roleRepository;
        this.userAccountRepository = userAccountRepository;
        this.notificationRepository = notificationRepository;
        this.sequenceDao = sequenceDao;
        this.auditRecorder = auditRecorder;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public ApprovalResponse approve(Long applicationId, Long actorId) {
        AdmissionApplication application = applicationRepository.findByIdForUpdate(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Admission application", applicationId));
        requireUndecided(application);
        requireEligibility(applicationId, application);

        // 1. Login account for the new student (username = applicant email).
        Role studentRole = roleRepository.findByCode(RoleCode.STUDENT.name())
                .orElseThrow(() -> new IllegalStateException(
                        "Role 'STUDENT' is missing; run the Flyway migrations"));
        String temporaryPassword = generateTemporaryPassword();
        UserAccount account = new UserAccount();
        account.setUsername(application.getEmail());
        account.setEmail(application.getEmail());
        account.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        account.setFullName(application.getFullName());
        account.setRole(studentRole);
        UserAccount savedAccount = userAccountRepository.save(account);

        // 2. Student profile with a DB-sequence-backed enrollment number.
        Student student = new Student();
        student.setUser(savedAccount);
        student.setEnrollmentNumber(generateEnrollmentNumber());
        student.setFullName(application.getFullName());
        student.setStatus(StudentStatus.ACTIVE);
        Student savedStudent = studentRepository.save(student);

        // 3. The ACTIVE enrollment; the partial unique index backs the invariant.
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(savedStudent);
        enrollment.setProgram(application.getProgram());
        enrollment.setBatch(application.getBatch());
        enrollment.setSection(application.getSection());
        enrollment.setAcademicYear(application.getAcademicYear());
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        Enrollment savedEnrollment = enrollmentRepository.save(enrollment);

        // 4. Audit trail for the decision and the enrollment (invariant #7).
        auditRecorder.record(actorId, "ADMISSION_APPROVED", "ADMISSION_APPLICATION",
                application.getId(),
                "application=" + application.getApplicationNumber()
                        + " student=" + savedStudent.getEnrollmentNumber());
        auditRecorder.record(actorId, "ENROLLMENT_CREATED", "ENROLLMENT",
                savedEnrollment.getId(),
                "student=" + savedStudent.getEnrollmentNumber()
                        + " section=" + application.getSection().getName());

        // 5. Decision notification for the new student's account.
        Notification notification = new Notification();
        notification.setUser(savedAccount);
        notification.setTitle("Admission approved");
        notification.setMessage(
                "Welcome, " + application.getFullName() + ". Your application "
                        + application.getApplicationNumber() + " has been approved and enrollment "
                        + savedStudent.getEnrollmentNumber() + " is active.");
        notificationRepository.save(notification);

        // 6. Mark the application decided inside the same transaction.
        application.setStatus(ApplicationStatus.APPROVED);
        application.setDecidedAt(Instant.now());
        application.setDecidedBy(actorAccount(actorId));

        return new ApprovalResponse(
                application.getId(),
                application.getApplicationNumber(),
                savedStudent.getId(),
                savedAccount.getId(),
                savedStudent.getEnrollmentNumber(),
                savedAccount.getUsername(),
                temporaryPassword);
    }

    @Transactional
    public void reject(Long applicationId, String reason, Long actorId) {
        AdmissionApplication application = applicationRepository.findByIdForUpdate(applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Admission application", applicationId));
        requireUndecided(application);

        application.setStatus(ApplicationStatus.REJECTED);
        application.setDecisionReason(reason.trim());
        application.setDecidedAt(Instant.now());
        application.setDecidedBy(actorAccount(actorId));

        auditRecorder.record(actorId, "ADMISSION_REJECTED", "ADMISSION_APPLICATION",
                application.getId(),
                "application=" + application.getApplicationNumber() + " reason=" + reason.trim());
    }

    private void requireUndecided(AdmissionApplication application) {
        if (application.getStatus().isDecided()) {
            throw new ConflictException("Application " + application.getApplicationNumber()
                    + " is already " + application.getStatus().name().toLowerCase(Locale.ROOT));
        }
    }

    private UserAccount actorAccount(Long actorId) {
        return userAccountRepository.findById(actorId)
                .orElseThrow(() -> new ResourceNotFoundException("User", actorId));
    }

    private void requireEligibility(Long applicationId, AdmissionApplication application) {
        List<String> pending = new ArrayList<>();
        for (DocumentType type : MANDATORY_DOCUMENTS) {
            AdmissionDocument document =
                    documentRepository.findByApplicationIdAndDocumentType(applicationId, type).orElse(null);
            if (document == null || !document.isVerified()) {
                pending.add(document == null ? type + " (missing)" : type + " (unverified)");
            }
        }
        if (!pending.isEmpty()) {
            throw new BusinessRuleException(
                    "Document checklist is not complete: " + String.join(", ", pending));
        }

        Section section = sectionRepository.getReferenceById(application.getSection().getId());
        Batch batch = batchRepository.getReferenceById(application.getBatch().getId());
        if (enrollmentRepository.countBySectionIdAndStatus(section.getId(), EnrollmentStatus.ACTIVE)
                >= section.getSeatLimit()) {
            throw new BusinessRuleException("Section '" + section.getName() + "' has no seats left");
        }
        if (enrollmentRepository.countByBatchIdAndStatus(batch.getId(), EnrollmentStatus.ACTIVE)
                >= batch.getSeatLimit()) {
            throw new BusinessRuleException("Batch '" + batch.getName() + "' has no seats left");
        }
    }

    private String generateEnrollmentNumber() {
        long number = sequenceDao.nextVal(ENROLLMENT_SEQUENCE);
        return "STU-" + Year.now().getValue() + "-" + String.format("%06d", number);
    }

    private String generateTemporaryPassword() {
        SecureRandom random = new SecureRandom();
        StringBuilder password = new StringBuilder(TEMP_PASSWORD_LENGTH);
        for (int i = 0; i < TEMP_PASSWORD_LENGTH; i++) {
            password.append(TEMP_PASSWORD_ALPHABET.charAt(random.nextInt(TEMP_PASSWORD_ALPHABET.length())));
        }
        return password.toString();
    }
}
