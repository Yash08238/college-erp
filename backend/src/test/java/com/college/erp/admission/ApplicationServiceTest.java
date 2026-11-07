package com.college.erp.admission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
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
import com.college.erp.admission.service.ApplicationService;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.InvalidRequestException;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    @Mock
    private AdmissionApplicationRepository applicationRepository;

    @Mock
    private AcademicYearRepository academicYearRepository;

    @Mock
    private ProgramRepository programRepository;

    @Mock
    private BatchRepository batchRepository;

    @Mock
    private SectionRepository sectionRepository;

    @Mock
    private SequenceDao sequenceDao;

    @Mock
    private AuditRecorder auditRecorder;

    private ApplicationService applicationService;

    @BeforeEach
    void setUp() {
        applicationService = new ApplicationService(
                applicationRepository,
                academicYearRepository,
                programRepository,
                batchRepository,
                sectionRepository,
                sequenceDao,
                auditRecorder);
    }

    @Test
    void createNormalisesEmailAndGeneratesAnApplicationNumber() {
        stubReferences();
        stubReferenceProxies();
        when(sequenceDao.nextVal("admission_number_seq")).thenReturn(7L);
        when(applicationRepository.save(any(AdmissionApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ApplicationResponse response = applicationService.create(request(), 1L);

        assertThat(response.email()).isEqualTo("applicant@example.com");
        assertThat(response.applicationNumber()).endsWith("-000007").startsWith("ADM-");
        assertThat(response.status()).isEqualTo(ApplicationStatus.SUBMITTED);
        verify(auditRecorder).record(
                eq(1L), eq("ADMISSION_APPLICATION_SUBMITTED"), any(), any(), any());
    }

    @Test
    void createRejectsAnEmailWithAnOpenApplication() {
        stubReferences();
        when(applicationRepository.existsByEmailIgnoreCaseAndStatusIn(
                "applicant@example.com", ApplicationStatus.openStatuses())).thenReturn(true);

        assertThatThrownBy(() -> applicationService.create(request(), 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
        verify(applicationRepository, never()).save(any(AdmissionApplication.class));
    }

    @Test
    void createRejectsASectionOutsideTheChosenBatch() {
        AcademicYear academicYear = academicYear();
        Program program = program();
        Batch batch = batch(program, academicYear);
        when(academicYearRepository.findById(4L)).thenReturn(Optional.of(academicYear));
        when(programRepository.findById(2L)).thenReturn(Optional.of(program));
        when(batchRepository.findById(3L)).thenReturn(Optional.of(batch));
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(sectionOtherBatch()));

        assertThatThrownBy(() -> applicationService.create(request(), 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Section does not belong to the chosen batch");
    }

    @Test
    void listRejectsAnUnknownStatusFilter() {
        assertThatThrownBy(() -> applicationService.list(0, 20, null, null, "WHAT", null, null))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("Unknown application status");
    }

    @Test
    void decidedApplicationsCanNoLongerBeEdited() {
        when(applicationRepository.findById(9L)).thenReturn(Optional.of(application(ApplicationStatus.APPROVED)));

        assertThatThrownBy(() -> applicationService.update(9L, request(), 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already decided");
    }

    @Test
    void underReviewTransitionIsAuditedOnce() {
        when(applicationRepository.findById(9L))
                .thenReturn(Optional.of(fullApplication(ApplicationStatus.SUBMITTED)));

        ApplicationResponse response = applicationService.markUnderReview(9L, 1L);

        assertThat(response.status()).isEqualTo(ApplicationStatus.UNDER_REVIEW);
        verify(auditRecorder).record(
                eq(1L), eq("ADMISSION_APPLICATION_UNDER_REVIEW"), any(), any(), any());
    }

    @Test
    void underReviewTransitionDoesNotRepeat() {
        when(applicationRepository.findById(9L)).thenReturn(Optional.of(application(ApplicationStatus.UNDER_REVIEW)));

        assertThatThrownBy(() -> applicationService.markUnderReview(9L, 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already under review");
        verify(auditRecorder, never()).record(any(), any(), any(), any(), any());
    }

    private void stubReferences() {
        AcademicYear academicYear = academicYear();
        Program program = program();
        Batch batch = batch(program, academicYear);
        when(academicYearRepository.findById(4L)).thenReturn(Optional.of(academicYear));
        when(programRepository.findById(2L)).thenReturn(Optional.of(program));
        when(batchRepository.findById(3L)).thenReturn(Optional.of(batch));
        when(sectionRepository.findById(5L)).thenReturn(Optional.of(sectionOf(batch)));
        when(applicationRepository.existsByEmailIgnoreCaseAndStatusIn(
                "applicant@example.com", ApplicationStatus.openStatuses())).thenReturn(false);
    }

    /** Proxies used when a successful create writes the relations onto the entity. */
    private void stubReferenceProxies() {
        AcademicYear academicYear = academicYear();
        Program program = program();
        Batch batch = batch(program, academicYear);
        when(academicYearRepository.getReferenceById(4L)).thenReturn(academicYear);
        when(programRepository.getReferenceById(2L)).thenReturn(program);
        when(batchRepository.getReferenceById(3L)).thenReturn(batch);
        when(sectionRepository.getReferenceById(5L)).thenReturn(sectionOf(batch));
    }

    private ApplicationRequest request() {
        return new ApplicationRequest(
                "Test Applicant",
                " Applicant@Example.com ",
                "9800000000",
                LocalDate.parse("2005-04-12"),
                "Pullman, VA",
                4L,
                2L,
                3L,
                5L);
    }

    private AcademicYear academicYear() {
        AcademicYear academicYear = new AcademicYear();
        academicYear.setId(4L);
        academicYear.setCode("2026-27");
        academicYear.setActive(true);
        return academicYear;
    }

    private Program program() {
        Program program = new Program();
        program.setId(2L);
        program.setName("B.Tech CSE");
        program.setActive(true);
        return program;
    }

    private Batch batch(Program program, AcademicYear academicYear) {
        Course course = new Course();
        course.setId(6L);
        course.setProgram(program);
        Batch batch = new Batch();
        batch.setId(3L);
        batch.setCourse(course);
        batch.setAcademicYear(academicYear);
        batch.setName("Batch 2026");
        batch.setSeatLimit(60);
        batch.setActive(true);
        return batch;
    }

    private Section sectionOf(Batch batch) {
        Section section = new Section();
        section.setId(5L);
        section.setBatch(batch);
        section.setName("A");
        section.setSeatLimit(30);
        section.setActive(true);
        return section;
    }

    private Section sectionOtherBatch() {
        Batch other = new Batch();
        other.setId(99L);
        Section section = new Section();
        section.setBatch(other);
        section.setActive(true);
        return section;
    }

    private AdmissionApplication application(ApplicationStatus status) {
        AdmissionApplication application = new AdmissionApplication();
        application.setId(9L);
        application.setApplicationNumber("ADM-2026-000001");
        application.setEmail("applicant@example.com");
        application.setStatus(status);
        return application;
    }

    private AdmissionApplication fullApplication(ApplicationStatus status) {
        AdmissionApplication full = application(status);
        AcademicYear academicYear = academicYear();
        Program program = program();
        Batch batch = batch(program, academicYear);
        full.setAcademicYear(academicYear);
        full.setProgram(program);
        full.setBatch(batch);
        full.setSection(sectionOf(batch));
        full.setFullName("Test Applicant");
        full.setPhone("9800000000");
        full.setDateOfBirth(LocalDate.parse("2005-04-12"));
        return full;
    }
}
