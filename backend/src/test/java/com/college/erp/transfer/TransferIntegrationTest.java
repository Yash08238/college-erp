package com.college.erp.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Department;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.domain.SubjectPrerequisite;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.DepartmentRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectPrerequisiteRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.AuditEntryRepository;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.attendance.domain.AttendanceCorrection;
import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.domain.AttendanceStatus;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.repository.AttendanceCorrectionRepository;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.support.AbstractIntegrationTest;
import com.college.erp.transfer.domain.TransferStatus;
import com.college.erp.transfer.repository.TransferRequestRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * End-to-end transfer invariants against a real PostgreSQL container: the approval transaction,
 * history preservation, seat races and authorisation. Runs in CI, where Docker is available.
 */
class TransferIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private ProgramRepository programRepository;

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private AcademicYearRepository academicYearRepository;

    @Autowired
    private BatchRepository batchRepository;

    @Autowired
    private SectionRepository sectionRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Autowired
    private SubjectPrerequisiteRepository subjectPrerequisiteRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private LectureSessionRepository lectureSessionRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private AttendanceCorrectionRepository attendanceCorrectionRepository;

    @Autowired
    private AuditEntryRepository auditEntryRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private TransferRequestRepository transferRequestRepository;

    @Test
    void approvalMovesTheStudentAndLeavesAttendanceHistoryUntouched() throws Exception {
        Fixture fixture = seed("move", 2);
        Student student = createStudent("student.move." + unique(), fixture.currentSection());
        UserAccount faculty = createAccount(
                "faculty.move." + unique(), "FACULTY", AccountStatus.ACTIVE);
        AttendanceRecord history = recordHistory(student, faculty, fixture);

        String studentToken = tokenFor(student);
        String adminToken = superAdminToken();
        long oldEnrollmentId = enrollmentRepository
                .findFirstByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE)
                .orElseThrow()
                .getId();

        long requestId = submit(studentToken, fixture.targetSection(), "Family relocation");

        long approvedBefore = auditCount("TRANSFER_APPROVED");
        long closedBefore = auditCount("ENROLLMENT_CLOSED");
        long createdBefore = auditCount("ENROLLMENT_CREATED");
        long invoiceBefore = auditCount("TRANSFER_INVOICE_STUB_ISSUED");
        long recordsBefore = attendanceRecordRepository.count();
        long correctionsBefore = attendanceCorrectionRepository.count();
        long lecturesBefore = lectureSessionRepository.count();

        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/approve")
                        .header("Authorization", bearer(adminToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andExpect(jsonPath("$.data.invoiceStubRef").value(org.hamcrest.Matchers.startsWith(
                        "TSTUB-")));

        Enrollment oldEnrollment = enrollmentRepository.findById(oldEnrollmentId).orElseThrow();
        assertThat(oldEnrollment.getStatus()).isEqualTo(EnrollmentStatus.CLOSED);
        assertThat(oldEnrollment.getEndDate()).isNotNull();
        assertThat(oldEnrollment.getSection().getId()).isEqualTo(fixture.currentSection().getId());
        assertThat(oldEnrollment.getBatch().getId()).isEqualTo(fixture.currentBatch().getId());
        assertThat(oldEnrollment.getProgram().getId()).isEqualTo(fixture.program().getId());

        Enrollment newEnrollment = enrollmentRepository
                .findFirstByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE)
                .orElseThrow();
        assertThat(newEnrollment.getId()).isNotEqualTo(oldEnrollmentId);
        assertThat(newEnrollment.getSection().getId()).isEqualTo(fixture.targetSection().getId());
        assertThat(newEnrollment.getBatch().getId()).isEqualTo(fixture.targetBatch().getId());
        assertThat(newEnrollment.getAcademicYear().getId())
                .isEqualTo(fixture.targetBatch().getAcademicYear().getId());
        assertThat(newEnrollment.getProgram().getId()).isEqualTo(fixture.program().getId());
        assertThat(enrollmentsOf(student)).isEqualTo(2);

        assertThat(attendanceRecordRepository.count()).isEqualTo(recordsBefore);
        assertThat(attendanceCorrectionRepository.count()).isEqualTo(correctionsBefore);
        assertThat(lectureSessionRepository.count()).isEqualTo(lecturesBefore);
        AttendanceRecord record = attendanceRecordRepository.findById(history.getId()).orElseThrow();
        assertThat(record.getStatus()).isEqualTo(AttendanceStatus.PRESENT);
        assertThat(record.getStudent().getId()).isEqualTo(student.getId());
        assertThat(record.getLectureSession().getId())
                .isEqualTo(history.getLectureSession().getId());

        assertThat(auditCount("TRANSFER_APPROVED")).isEqualTo(approvedBefore + 1);
        assertThat(auditCount("ENROLLMENT_CLOSED")).isEqualTo(closedBefore + 1);
        assertThat(auditCount("ENROLLMENT_CREATED")).isEqualTo(createdBefore + 1);
        assertThat(auditCount("TRANSFER_INVOICE_STUB_ISSUED")).isEqualTo(invoiceBefore + 1);
        assertThat(notificationsFor(student.getUser().getId())).isEqualTo(1);

        String mine = mockMvc.perform(get("/api/v1/transfers/me")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(objectMapper.readTree(mine).path("data").path("content").get(0)
                .path("status").asText()).isEqualTo("APPROVED");
    }

    @Test
    void aSeatTakenAfterSubmissionStopsTheApproval() throws Exception {
        Fixture fixture = seed("seat", 1);
        Student applicant = createStudent("student.seat." + unique(), fixture.currentSection());
        long requestId = submit(tokenFor(applicant), fixture.targetSection(), "Better fit");

        // Someone else takes the last seat while the request waits for a decision.
        createStudent("student.seat.filler." + unique(), fixture.targetSection());

        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/approve")
                        .header("Authorization", bearer(superAdminToken())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"));

        assertThat(enrollmentRepository
                .findFirstByStudentIdAndStatus(applicant.getId(), EnrollmentStatus.ACTIVE)
                .orElseThrow()
                .getSection().getId()).isEqualTo(fixture.currentSection().getId());
        assertThat(enrollmentsOf(applicant)).isEqualTo(1);
    }

    @Test
    void twoApprovalsCannotSellTheLastSeatTwice() throws Exception {
        Fixture fixture = seed("race", 1);
        Student first = createStudent("student.race1." + unique(), fixture.currentSection());
        Student second = createStudent("student.race2." + unique(), fixture.currentSection());
        String adminToken = superAdminToken();
        long firstRequest = submit(tokenFor(first), fixture.targetSection(), "First applicant");
        long secondRequest = submit(tokenFor(second), fixture.targetSection(), "Second applicant");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> outcomes = new ArrayList<>();
        for (long requestId : List.of(firstRequest, secondRequest)) {
            outcomes.add(pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/v1/transfers/" + requestId + "/approve")
                                .header("Authorization", bearer(adminToken)))
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }
        start.countDown();
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> outcome : outcomes) {
            statuses.add(outcome.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(enrollmentRepository.countBySectionIdAndStatus(
                fixture.targetSection().getId(), EnrollmentStatus.ACTIVE)).isEqualTo(1);
        List<TransferStatus> decided = List.of(firstRequest, secondRequest).stream()
                .map(id -> transferRequestRepository.findById(id).orElseThrow().getStatus())
                .toList();
        assertThat(decided).containsExactlyInAnyOrder(
                TransferStatus.APPROVED, TransferStatus.PENDING);
    }

    @Test
    void onlySuperAdminMayDecideOrListTheQueue() throws Exception {
        Fixture fixture = seed("rbac", 2);
        Student student = createStudent("student.rbac." + unique(), fixture.currentSection());
        String studentToken = tokenFor(student);
        long requestId = submit(studentToken, fixture.targetSection(), "Reason");

        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/approve")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());

        UserAccount officer = createAccount(
                "officer.rbac." + unique(), "ADMISSION_OFFICER", AccountStatus.ACTIVE);
        String officerToken = login(officer.getUsername(), "TestPassword123");
        mockMvc.perform(get("/api/v1/transfers")
                        .header("Authorization", bearer(officerToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/reject")
                        .header("Authorization", bearer(officerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"No\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/approve"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aStudentCannotReadAnotherStudentsRequest() throws Exception {
        Fixture fixture = seed("owner", 2);
        Student owner = createStudent("student.owner." + unique(), fixture.currentSection());
        Student stranger = createStudent("student.owner2." + unique(), fixture.currentSection());
        long requestId = submit(tokenFor(owner), fixture.targetSection(), "Reason");

        mockMvc.perform(get("/api/v1/transfers/" + requestId)
                        .header("Authorization", bearer(tokenFor(stranger))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/transfers/" + requestId)
                        .header("Authorization", bearer(tokenFor(owner))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentId").value(owner.getId()));
        mockMvc.perform(get("/api/v1/transfers/" + requestId)
                        .header("Authorization", bearer(superAdminToken())))
                .andExpect(status().isOk());
    }

    @Test
    void aSecondPendingRequestIsRefusedAndTheSameSectionIsRefused() throws Exception {
        Fixture fixture = seed("dup", 2);
        Student student = createStudent("student.dup." + unique(), fixture.currentSection());
        String token = tokenFor(student);
        submit(token, fixture.targetSection(), "First");

        mockMvc.perform(post("/api/v1/transfers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(fixture.targetSection(), "Second")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));

        Student other = createStudent("student.dup2." + unique(), fixture.currentSection());
        mockMvc.perform(post("/api/v1/transfers")
                        .header("Authorization", bearer(tokenFor(other)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(fixture.currentSection(), "Same place")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anUnmetPrerequisiteIsRefusedAtSubmission() throws Exception {
        Fixture fixture = seed("prereq", 2);
        Student student = createStudent("student.prereq." + unique(), fixture.currentSection());
        addForeignPrerequisite(fixture);

        mockMvc.perform(post("/api/v1/transfers")
                        .header("Authorization", bearer(tokenFor(student)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(fixture.targetSection(), "Wants the new course")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message").value(
                        org.hamcrest.Matchers.containsString("MA201")));

        assertThat(enrollmentsOf(student)).isEqualTo(1);
    }

    @Test
    void rejectionNeedsAReasonAndChangesNothingElse() throws Exception {
        Fixture fixture = seed("reject", 2);
        Student student = createStudent("student.reject." + unique(), fixture.currentSection());
        long requestId = submit(tokenFor(student), fixture.targetSection(), "Please move me");
        String adminToken = superAdminToken();

        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/reject")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/transfers/" + requestId + "/reject")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Seats reserved for the new intake\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"))
                .andExpect(jsonPath("$.data.decisionReason")
                        .value("Seats reserved for the new intake"));

        assertThat(enrollmentsOf(student)).isEqualTo(1);
        assertThat(enrollmentRepository
                .findFirstByStudentIdAndStatus(student.getId(), EnrollmentStatus.ACTIVE)
                .orElseThrow()
                .getSection().getId()).isEqualTo(fixture.currentSection().getId());
        assertThat(notificationsFor(student.getUser().getId())).isEqualTo(1);
        assertThat(auditCount("TRANSFER_REJECTED")).isGreaterThanOrEqualTo(1);
    }

    /* ----------------------------------------------------------------- fixturing */

    private Fixture seed(String tag, int targetSeats) {
        String suffix = unique();
        Department department = new Department();
        department.setCode("D-" + suffix);
        department.setName("Department " + suffix);
        department = departmentRepository.save(department);

        Program program = new Program();
        program.setDepartment(department);
        program.setCode("P-" + suffix);
        program.setName("Program " + suffix);
        program.setDegreeLevel("UG");
        program.setDurationYears(4);
        program = programRepository.save(program);

        Course currentCourse = createCourse(program, "C1-" + suffix, "Course One " + suffix);
        Course targetCourse = createCourse(program, "C2-" + suffix, "Course Two " + suffix);

        AcademicYear currentYear = createYear("Y1-" + suffix, LocalDate.of(2026, 7, 1));
        AcademicYear targetYear = createYear("Y2-" + suffix, LocalDate.of(2027, 7, 1));

        Batch currentBatch = createBatch(currentCourse, currentYear, "Batch A " + suffix);
        Batch targetBatch = createBatch(targetCourse, targetYear, "Batch B " + suffix);

        Section currentSection = createSection(currentBatch, "Section A " + tag, 60);
        Section targetSection = createSection(targetBatch, "Section B " + tag, targetSeats);

        Subject currentSubject = createSubject(currentCourse, "S-" + suffix, "Subject " + suffix);

        return new Fixture(program, currentCourse, targetCourse, currentBatch, targetBatch,
                currentSection, targetSection, currentSubject);
    }

    private AttendanceRecord recordHistory(Student student, UserAccount faculty, Fixture fixture) {
        LectureSession lecture = new LectureSession();
        lecture.setSubject(fixture.currentSubject());
        lecture.setSection(fixture.currentSection());
        lecture.setFaculty(faculty);
        lecture.setSessionDate(LocalDate.of(2026, 10, 1));
        lecture.setStartTime(LocalTime.of(9, 0));
        lecture.setEndTime(LocalTime.of(10, 0));
        lecture.setRoom("Room 12");
        LectureSession savedLecture = lectureSessionRepository.save(lecture);

        AttendanceRecord record = new AttendanceRecord();
        record.setLectureSession(savedLecture);
        record.setStudent(student);
        record.setStatus(AttendanceStatus.PRESENT);
        record.setMarkedBy(faculty);
        record.setMarkedAt(Instant.now());
        AttendanceRecord savedRecord = attendanceRecordRepository.save(record);

        AttendanceCorrection correction = new AttendanceCorrection();
        correction.setAttendanceRecord(savedRecord);
        correction.setPreviousStatus(AttendanceStatus.ABSENT);
        correction.setNewStatus(AttendanceStatus.PRESENT);
        correction.setReason("Roll-call slip");
        correction.setCorrectedBy(faculty);
        correction.setCorrectedAt(Instant.now());
        attendanceCorrectionRepository.save(correction);
        return savedRecord;
    }

    private void addForeignPrerequisite(Fixture fixture) {
        Course thirdCourse = createCourse(
                fixture.program(), "C3-" + unique(), "Course Three " + unique());
        Subject foreign = createSubject(thirdCourse, "MA201-" + unique(), "Advanced Mathematics");
        Subject targetSubject = createSubject(
                fixture.targetCourse(), "DS101-" + unique(), "Data Structures");
        SubjectPrerequisite link = new SubjectPrerequisite();
        link.setSubject(targetSubject);
        link.setPrerequisiteSubject(foreign);
        subjectPrerequisiteRepository.save(link);
    }

    private Course createCourse(Program program, String code, String name) {
        Course course = new Course();
        course.setProgram(program);
        course.setCode(code);
        course.setName(name);
        course.setSemesterCount(8);
        return courseRepository.save(course);
    }

    private AcademicYear createYear(String code, LocalDate startDate) {
        AcademicYear year = new AcademicYear();
        year.setCode(code);
        year.setStartDate(startDate);
        year.setEndDate(startDate.plusYears(1).minusDays(1));
        year.setCurrent(false);
        return academicYearRepository.save(year);
    }

    private Batch createBatch(Course course, AcademicYear year, String name) {
        Batch batch = new Batch();
        batch.setCourse(course);
        batch.setAcademicYear(year);
        batch.setName(name);
        batch.setSeatLimit(60);
        return batchRepository.save(batch);
    }

    private Section createSection(Batch batch, String name, int seatLimit) {
        Section section = new Section();
        section.setBatch(batch);
        section.setName(name);
        section.setSeatLimit(seatLimit);
        return sectionRepository.save(section);
    }

    private Subject createSubject(Course course, String code, String name) {
        Subject subject = new Subject();
        subject.setCourse(course);
        subject.setCode(code);
        subject.setName(name);
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        return subjectRepository.save(subject);
    }

    private Student createStudent(String username, Section section) {
        UserAccount account = createAccount(username, "STUDENT", AccountStatus.ACTIVE);
        Student student = new Student();
        student.setUser(account);
        student.setEnrollmentNumber("STU-T-" + unique());
        student.setFullName(account.getFullName());
        student = studentRepository.save(student);

        Batch batch = section.getBatch();
        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setProgram(batch.getCourse().getProgram());
        enrollment.setBatch(batch);
        enrollment.setSection(section);
        enrollment.setAcademicYear(batch.getAcademicYear());
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollmentRepository.save(enrollment);
        return student;
    }

    private long submit(String token, Section targetSection, String reason) throws Exception {
        String response = mockMvc.perform(post("/api/v1/transfers")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferBody(targetSection, reason)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private String transferBody(Section targetSection, String reason) {
        return "{\"toBatchId\":" + targetSection.getBatch().getId()
                + ",\"toSectionId\":" + targetSection.getId()
                + ",\"reason\":\"" + reason + "\"}";
    }

    private String tokenFor(Student student) throws Exception {
        return login(student.getUser().getUsername(), "TestPassword123");
    }

    private long enrollmentsOf(Student student) {
        return enrollmentRepository.findAll().stream()
                .filter(enrollment -> enrollment.getStudent().getId().equals(student.getId()))
                .count();
    }

    private long notificationsFor(Long userId) {
        return notificationRepository.findAll().stream()
                .filter(notification -> notification.getUser().getId().equals(userId))
                .count();
    }

    private long auditCount(String action) {
        return auditEntryRepository.findAll().stream()
                .filter(entry -> action.equals(entry.getAction()))
                .count();
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private record Fixture(
            Program program,
            Course currentCourse,
            Course targetCourse,
            Batch currentBatch,
            Batch targetBatch,
            Section currentSection,
            Section targetSection,
            Subject currentSubject) {
    }
}
