package com.college.erp.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ForbiddenOperationException;
import com.college.erp.common.exception.InvalidRequestException;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.transfer.domain.TransferRequest;
import com.college.erp.transfer.domain.TransferStatus;
import com.college.erp.transfer.dto.TransferRequestInput;
import com.college.erp.transfer.dto.TransferResponse;
import com.college.erp.transfer.repository.TransferRequestRepository;
import com.college.erp.transfer.service.TransferPrerequisitePolicy;
import com.college.erp.transfer.service.TransferRules;
import com.college.erp.transfer.service.TransferService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Attacks submission: eligibility, seats, prerequisites and the one-pending rule. */
@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    private static final Long STUDENT_USER_ID = 70L;

    @Mock
    private TransferRequestRepository transferRequestRepository;
    @Mock
    private BatchRepository batchRepository;
    @Mock
    private SectionRepository sectionRepository;
    @Mock
    private EnrollmentRepository enrollmentRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private TransferPrerequisitePolicy prerequisitePolicy;
    @Mock
    private AuditRecorder auditRecorder;

    private TransferService transferService;

    @BeforeEach
    void setUp() {
        TransferRules rules = new TransferRules(
                batchRepository, sectionRepository, enrollmentRepository, studentRepository,
                userAccountRepository, prerequisitePolicy);
        transferService = new TransferService(transferRequestRepository, rules, auditRecorder);
    }

    @Test
    void submitStoresThePendingRequestWithTheCurrentEnrollmentAndTrimmedReason() {
        Student student = student(1L);
        Enrollment active = activeEnrollment(student);
        Batch targetBatch = targetBatch();
        Section targetSection = section(20L, targetBatch);
        stubStudentAndEnrollment(student, active);
        stubOpenRequest(student, false);
        stubTarget(targetBatch, targetSection);
        stubSeats(20L, 2L, 0L, 0L);
        when(transferRequestRepository.save(any(TransferRequest.class))).thenAnswer(invocation -> {
            TransferRequest saved = invocation.getArgument(0);
            saved.setId(9L);
            return saved;
        });

        TransferResponse response = transferService.submit(
                new TransferRequestInput(2L, 20L, "  Family relocation  "), STUDENT_USER_ID);

        assertThat(response.id()).isEqualTo(9L);
        assertThat(response.status()).isEqualTo(TransferStatus.PENDING);
        assertThat(response.reason()).isEqualTo("Family relocation");
        assertThat(response.fromEnrollmentId()).isEqualTo(5L);
        assertThat(response.fromSectionId()).isEqualTo(4L);
        assertThat(response.toSectionId()).isEqualTo(20L);
        assertThat(response.toCourseCode()).isEqualTo("BSC-CS");
        assertThat(response.decidedById()).isNull();
        verify(prerequisitePolicy).verify(
                student, active.getBatch().getCourse(), targetBatch.getCourse());
        verify(auditRecorder).record(eq(STUDENT_USER_ID), eq("TRANSFER_REQUESTED"),
                eq("TRANSFER_REQUEST"), eq(9L), any());
    }

    @Test
    void aSecondPendingRequestIsRefusedBeforeAnythingIsReadFromTheCatalogue() {
        Student student = student(1L);
        stubStudentAndEnrollment(student, activeEnrollment(student));
        stubOpenRequest(student, true);

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Again"), STUDENT_USER_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already pending");

        verify(transferRequestRepository, never()).save(any());
        verifyNoInteractions(batchRepository, sectionRepository);
    }

    @Test
    void aTargetSectionEqualToTheCurrentSectionIsRefused() {
        Student student = student(1L);
        Enrollment active = activeEnrollment(student);
        Batch targetBatch = targetBatch();
        Section currentSection = section(4L, targetBatch);
        stubStudentAndEnrollment(student, active);
        stubOpenRequest(student, false);
        stubTarget(targetBatch, currentSection);

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 4L, "Same place"), STUDENT_USER_ID))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("current section");

        verify(transferRequestRepository, never()).save(any());
    }

    @Test
    void aFullTargetSectionIsRefused() {
        Student student = student(1L);
        Enrollment active = activeEnrollment(student);
        Batch targetBatch = targetBatch();
        Section targetSection = section(20L, targetBatch);
        targetSection.setSeatLimit(30);
        stubStudentAndEnrollment(student, active);
        stubOpenRequest(student, false);
        stubTarget(targetBatch, targetSection);
        when(enrollmentRepository.countBySectionIdAndStatus(20L, EnrollmentStatus.ACTIVE))
                .thenReturn(30L);

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Move"), STUDENT_USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no seats left");

        verify(transferRequestRepository, never()).save(any());
    }

    @Test
    void anInactiveTargetBatchIsRefused() {
        Student student = student(1L);
        Batch targetBatch = targetBatch();
        targetBatch.setActive(false);
        stubStudentAndEnrollment(student, activeEnrollment(student));
        stubOpenRequest(student, false);
        when(batchRepository.findById(2L)).thenReturn(Optional.of(targetBatch));

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Move"), STUDENT_USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inactive");

        verify(transferRequestRepository, never()).save(any());
    }

    @Test
    void aSectionFromAnotherBatchIsRefused() {
        Student student = student(1L);
        Batch targetBatch = targetBatch();
        Section foreignSection = section(20L, targetBatch());
        foreignSection.getBatch().setId(99L);
        stubStudentAndEnrollment(student, activeEnrollment(student));
        stubOpenRequest(student, false);
        when(batchRepository.findById(2L)).thenReturn(Optional.of(targetBatch));
        when(sectionRepository.findById(20L)).thenReturn(Optional.of(foreignSection));

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Move"), STUDENT_USER_ID))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("does not belong to the chosen batch");
    }

    @Test
    void anUnmetPrerequisiteStopsTheRequest() {
        Student student = student(1L);
        Enrollment active = activeEnrollment(student);
        Batch targetBatch = targetBatch();
        Section targetSection = section(20L, targetBatch);
        stubStudentAndEnrollment(student, active);
        stubOpenRequest(student, false);
        stubTarget(targetBatch, targetSection);
        stubSeats(20L, 2L, 0L, 0L);
        org.mockito.Mockito.doThrow(new BusinessRuleException("missing MA201"))
                .when(prerequisitePolicy).verify(student, active.getBatch().getCourse(),
                        targetBatch.getCourse());

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Move"), STUDENT_USER_ID))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("MA201");

        verify(transferRequestRepository, never()).save(any());
        verifyNoInteractions(auditRecorder);
    }

    @Test
    void anAccountWithoutAStudentProfileIsForbidden() {
        when(studentRepository.findByUserId(STUDENT_USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Move"), STUDENT_USER_ID))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void anAccountWithoutAnActiveEnrollmentIsForbidden() {
        Student student = student(1L);
        when(studentRepository.findByUserId(STUDENT_USER_ID)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findFirstByStudentIdAndStatus(
                student.getId(), EnrollmentStatus.ACTIVE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.submit(
                new TransferRequestInput(2L, 20L, "Move"), STUDENT_USER_ID))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("no active enrollment");
    }

    @Test
    void aStudentMayOnlyReadTheirOwnRequest() {
        Student student = student(1L);
        TransferRequest request = storedRequest(student(2L));
        when(transferRequestRepository.findById(9L)).thenReturn(Optional.of(request));
        when(studentRepository.findByUserId(STUDENT_USER_ID)).thenReturn(Optional.of(student));

        assertThatThrownBy(() -> transferService.get(9L, STUDENT_USER_ID, RoleCode.STUDENT.name()))
                .isInstanceOf(ForbiddenOperationException.class)
                .hasMessageContaining("another student");
    }

    @Test
    void superAdminMayReadAnyRequest() {
        TransferRequest request = storedRequest(student(2L));
        when(transferRequestRepository.findById(9L)).thenReturn(Optional.of(request));

        TransferResponse response =
                transferService.get(9L, 1L, RoleCode.SUPER_ADMIN.name());

        assertThat(response.id()).isEqualTo(9L);
        assertThat(response.studentName()).isEqualTo("Other Student");
        verifyNoInteractions(studentRepository);
    }

    /* ------------------------------------------------------------ helpers */

    private void stubStudentAndEnrollment(Student student, Enrollment enrollment) {
        when(studentRepository.findByUserId(STUDENT_USER_ID)).thenReturn(Optional.of(student));
        when(enrollmentRepository.findFirstByStudentIdAndStatus(
                student.getId(), EnrollmentStatus.ACTIVE)).thenReturn(Optional.of(enrollment));
    }

    private void stubOpenRequest(Student student, boolean exists) {
        when(transferRequestRepository.existsByStudentIdAndStatus(
                student.getId(), TransferStatus.PENDING)).thenReturn(exists);
    }

    private void stubTarget(Batch batch, Section section) {
        when(batchRepository.findById(batch.getId())).thenReturn(Optional.of(batch));
        when(sectionRepository.findById(section.getId())).thenReturn(Optional.of(section));
    }

    private void stubSeats(long sectionId, long batchId, long sectionCount, long batchCount) {
        when(enrollmentRepository.countBySectionIdAndStatus(sectionId, EnrollmentStatus.ACTIVE))
                .thenReturn(sectionCount);
        when(enrollmentRepository.countByBatchIdAndStatus(batchId, EnrollmentStatus.ACTIVE))
                .thenReturn(batchCount);
    }

    private Student student(Long id) {
        Student student = new Student();
        student.setId(id);
        student.setFullName(id == 1L ? "Asha Rao" : "Other Student");
        student.setEnrollmentNumber("STU-2026-00000" + id);
        student.setUser(userAccount(id));
        return student;
    }

    private UserAccount userAccount(Long id) {
        UserAccount account = new UserAccount();
        account.setId(id == 1L ? STUDENT_USER_ID : 71L);
        account.setUsername("student" + id);
        account.setFullName(id == 1L ? "Asha Rao" : "Other Student");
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

    private TransferRequest storedRequest(Student student) {
        TransferRequest request = new TransferRequest();
        request.setId(9L);
        request.setStudent(student);
        request.setFromEnrollment(activeEnrollment(student));
        Batch targetBatch = targetBatch();
        request.setToBatch(targetBatch);
        request.setToSection(section(20L, targetBatch));
        request.setReason("Family relocation");
        request.setStatus(TransferStatus.PENDING);
        return request;
    }

    private Batch targetBatch() {
        return batch(2L, "Batch B", course(2L, "BSC-CS", "B.Sc Computer Science"),
                academicYear(2L, "2027-28"));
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
