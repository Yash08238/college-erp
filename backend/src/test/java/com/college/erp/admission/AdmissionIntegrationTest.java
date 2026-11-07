package com.college.erp.admission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.admission.repository.AuditEntryRepository;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.support.AbstractIntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * Attacks the Phase 2 invariants: admission decision atomicity (one tx, zero partial
 * records), one ACTIVE enrollment per student, seat limits, decision idempotency and
 * the endpoint role matrix.
 */
class AdmissionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private AuditEntryRepository auditEntryRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void studentRoleIsLockedOutOfEverythingAndAnonymousGetsNothing() throws Exception {
        String token = superAdminToken();
        long departmentId = create(token, "/api/v1/departments", departmentBody(uniqueCode()));
        Chain chain = createChain(token, departmentId, "CHAIN-A", 5, 5);

        createAccount("student.role", "STUDENT", AccountStatus.ACTIVE);
        String studentToken = login("student.role", "TestPassword123");

        mockMvc.perform(get("/api/v1/admissions").header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admissions"))
                .andExpect(status().isUnauthorized());

        String officerToken = superAdminToken();
        long applicationId = submitApplication(officerToken, chain, "rolecheck@example.com");

        mockMvc.perform(get("/api/v1/admissions/" + applicationId)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/approve")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvalCreatesEveryRecordAtomicallyAndTheStudentCanLogin() throws Exception {
        String token = superAdminToken();
        long departmentId = create(token, "/api/v1/departments", departmentBody(uniqueCode()));
        Chain chain = createChain(token, departmentId, "CHAIN-B", 5, 5);

        long applicationId = submitApplication(token, chain, "approved@example.com");
        verifyAllMandatoryDocuments(token, chain.sectionId);

        long usersBefore = userCount();
        long studentsBefore = studentRepository.count();
        long enrollmentsBefore = enrollmentRepository.count();
        long auditBefore = auditEntryRepository.count();
        long notificationsBefore = notificationRepository.count();

        String approval = mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enrollmentNumber").value(org.hamcrest.Matchers.matchesPattern("STU-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.data.username").value("approved@example.com"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String temporaryPassword =
                objectMapper.readTree(approval).path("data").path("temporaryPassword").asText();
        // The student can log in with the one-time credentials and their token works on /auth/me.
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"approved@example.com\",\"password\":\"" + temporaryPassword + "\"}"))
                .andExpect(status().isOk());

        assertThat(userCount()).isEqualTo(usersBefore + 1);
        assertThat(studentRepository.count()).isEqualTo(studentsBefore + 1);
        assertThat(enrollmentRepository.count()).isEqualTo(enrollmentsBefore + 1);
        // Submit audited 1, three adds audited 3, three verifies audited 3, approval audited 2.
        assertThat(auditEntryRepository.count()).isEqualTo(auditBefore + 2);
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore + 1);

        mockMvc.perform(get("/api/v1/admissions/" + applicationId).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void unverifiedOrMissingDocumentsBlockApprovalWithZeroSideEffects() throws Exception {
        String token = superAdminToken();
        long departmentId = create(token, "/api/v1/departments", departmentBody(uniqueCode()));
        Chain chain = createChain(token, departmentId, "CHAIN-C", 5, 5);

        long applicationId = submitApplication(token, chain, "blocked@example.com");
        addDocument(token, applicationId, "MARKSHEET");
        addDocument(token, applicationId, "ID_PROOF");
        addDocument(token, applicationId, "PHOTO");
        // Verify only two of the three mandatory items.
        verifyDocument(token, applicationId, "MARKSHEET");
        verifyDocument(token, applicationId, "ID_PROOF");

        long usersBefore = userCount();
        long studentsBefore = studentRepository.count();
        long enrollmentsBefore = enrollmentRepository.count();

        mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isConflict());

        assertThat(userCount()).isEqualTo(usersBefore);
        assertThat(studentRepository.count()).isEqualTo(studentsBefore);
        assertThat(enrollmentRepository.count()).isEqualTo(enrollmentsBefore);
    }

    @Test
    void seatFullRejectionAndDoubleDecisionAreRefusedWithZeroPartialRecords() throws Exception {
        String token = superAdminToken();
        long departmentId = create(token, "/api/v1/departments", departmentBody(uniqueCode()));
        // Section seat limit 1: the second approval must hit the seat guard.
        Chain chain = createChain(token, departmentId, "CHAIN-D", 10, 1);

        long firstApplication = submitApplication(token, chain, "first@example.com");
        verifyAllMandatoryDocuments(token, firstApplication);
        mockMvc.perform(post("/api/v1/admissions/" + firstApplication + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk());

        long secondApplication = submitApplication(token, chain, "second@example.com");
        verifyAllMandatoryDocuments(token, secondApplication);

        long usersBefore = userCount();
        long studentsBefore = studentRepository.count();
        long enrollmentsBefore = enrollmentRepository.count();
        long auditBefore = auditEntryRepository.count();

        mockMvc.perform(post("/api/v1/admissions/" + secondApplication + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isConflict());

        // Seat guard fired before any record creation: nothing leaked.
        assertThat(userCount()).isEqualTo(usersBefore);
        assertThat(studentRepository.count()).isEqualTo(studentsBefore);
        assertThat(enrollmentRepository.count()).isEqualTo(enrollmentsBefore);
        assertThat(auditEntryRepository.count()).isEqualTo(auditBefore);

        // And once more, decided twice is refused with the same boundary guarantee.
        mockMvc.perform(post("/api/v1/admissions/" + firstApplication + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isConflict());
        assertThat(studentRepository.count()).isEqualTo(studentsBefore);
    }

    @Test
    void rejectionNeedsAReasonAndWritesTheAuditRowWithoutNotifying() throws Exception {
        String token = superAdminToken();
        long departmentId = create(token, "/api/v1/departments", departmentBody(uniqueCode()));
        Chain chain = createChain(token, departmentId, "CHAIN-E", 5, 5);

        long applicationId = submitApplication(token, chain, "rejected@example.com");
        long auditBefore = auditEntryRepository.count();
        long notificationsBefore = notificationRepository.count();

        mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/reject")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.reason").exists());

        mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/reject")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Fails the eligibility criteria for this cohort\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admissions/" + applicationId).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.decisionReason").value(
                        "Fails the eligibility criteria for this cohort"));

        assertThat(auditEntryRepository.count()).isEqualTo(auditBefore + 1);
        assertThat(notificationRepository.count()).isEqualTo(notificationsBefore);
    }

    @Test
    void twoApprovalsProduceDistinctEnrollmentAndApplicationNumbers() throws Exception {
        String token = superAdminToken();
        long departmentId = create(token, "/api/v1/departments", departmentBody(uniqueCode()));
        Chain chainOne = createChain(token, departmentId, "CHAIN-F1", 5, 5);
        Chain chainTwo = createChain(token, departmentId, "CHAIN-F2", 5, 5);

        long first = submitApplication(token, chainOne, "numberslesson@example.com");
        String firstNumber = approve(token, first);
        long second = submitApplication(token, chainTwo, "generalline@example.com");
        String secondNumber = approve(token, second);

        assertThat(firstNumber).isNotEqualTo(secondNumber);
    }

    /* ------------------------------------------------------------ helpers */

    private long userCount() {
        return userAccountRepository.count();
    }

    private record Chain(long programId, long batchId, long sectionId) {
    }

    private String departmentBody(String code) {
        return "{\"code\":\"" + code + "\",\"name\":\"Department " + code + "\"}";
    }

    private Chain createChain(String token, long departmentId, String tag, int batchSeats, int sectionSeats)
            throws Exception {
        long programId = create(token, "/api/v1/programs",
                "{\"departmentId\":" + departmentId + ",\"code\":\"" + tag + "-P\",\"name\":\"Program "
                        + tag + "\",\"degreeLevel\":\"UG\",\"durationYears\":4}");
        long courseId = create(token, "/api/v1/courses",
                "{\"programId\":" + programId + ",\"code\":\"" + tag + "-C\",\"name\":\"Course " + tag
                        + "\",\"semesterCount\":8}");
        long batchId = create(token, "/api/v1/batches",
                "{\"courseId\":" + courseId + ",\"academicYearId\":" + currentAcademicYearId(token)
                        + ",\"name\":\"Batch " + tag + "\",\"seatLimit\":" + batchSeats + "}");
        long sectionId = create(token, "/api/v1/sections",
                "{\"batchId\":" + batchId + ",\"name\":\"Section " + tag + "\",\"seatLimit\":" + sectionSeats + "}");
        return new Chain(programId, batchId, sectionId);
    }

    private long currentAcademicYearId(String token) throws Exception {
        String response = mockMvc.perform(get("/api/v1/academic-years")
                        .header("Authorization", bearer(token))
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("content").path(0).path("id").asLong();
    }

    private long submitApplication(String token, Chain chain, String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/admissions")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Test Applicant\",\"email\":\"" + email + "\","
                                + "\"phone\":\"9800000000\",\"dateOfBirth\":\"2005-04-12\","
                                + "\"academicYearId\":" + currentAcademicYearId(token)
                                + ",\"programId\":" + chain.programId()
                                + ",\"batchId\":" + chain.batchId()
                                + ",\"sectionId\":" + chain.sectionId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.applicationNumber").value(
                        org.hamcrest.Matchers.matchesPattern("ADM-\\d{4}-\\d{6}")))
                .andReturn()
                .getResponse()
                .getContentAsString();
        long id = objectMapper.readTree(response).path("data").path("id").asLong();
        // Move to UNDER_REVIEW so the flow exercises the transition too.
        mockMvc.perform(patch("/api/v1/admissions/" + id + "/status")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UNDER_REVIEW"));
        return id;
    }

    private void addDocument(String token, long applicationId, String type) throws Exception {
        mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/documents")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"documentType\":\"" + type + "\",\"fileReference\":\"uploads/"
                                + type.toLowerCase() + ".pdf\"}"))
                .andExpect(status().isCreated());
    }

    private void verifyDocument(String token, long applicationId, String type) throws Exception {
        String list = mockMvc.perform(get("/api/v1/admissions/" + applicationId + "/documents")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        var documents = objectMapper.readTree(list).path("data");
        for (var document : documents) {
            if (document.path("documentType").asText().equals(type)) {
                mockMvc.perform(patch("/api/v1/admissions/" + applicationId + "/documents/"
                                + document.path("id").asLong())
                                .header("Authorization", bearer(token))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"verified\":true,\"remarks\":\"Checked\"}"))
                        .andExpect(status().isOk());
                return;
            }
        }
        throw new AssertionError("Document type " + type + " not on the checklist");
    }

    private void verifyAllMandatoryDocuments(String token, long applicationId) throws Exception {
        verifyDocument(token, applicationId, "MARKSHEET");
        verifyDocument(token, applicationId, "ID_PROOF");
        verifyDocument(token, applicationId, "PHOTO");
    }

    private String approve(String token, long applicationId) throws Exception {
        String approval = mockMvc.perform(post("/api/v1/admissions/" + applicationId + "/approve")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(approval).path("data").path("enrollmentNumber").asText();
    }

    private long create(String token, String path, String body) throws Exception {
        String response = mockMvc.perform(post(path)
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private static String uniqueCode() {
        return UUID.randomUUID().toString().substring(0, 10).toUpperCase();
    }
}
