package com.college.erp.attendance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Department;
import com.college.erp.academic.domain.FacultySubjectAssignment;
import com.college.erp.academic.domain.Program;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.academic.repository.AcademicYearRepository;
import com.college.erp.academic.repository.BatchRepository;
import com.college.erp.academic.repository.CourseRepository;
import com.college.erp.academic.repository.DepartmentRepository;
import com.college.erp.academic.repository.FacultySubjectAssignmentRepository;
import com.college.erp.academic.repository.ProgramRepository;
import com.college.erp.academic.repository.SectionRepository;
import com.college.erp.academic.repository.SubjectRepository;
import com.college.erp.admission.domain.Enrollment;
import com.college.erp.admission.domain.EnrollmentStatus;
import com.college.erp.admission.domain.Student;
import com.college.erp.admission.repository.AuditEntryRepository;
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.NotificationRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.attendance.domain.AttendanceRecord;
import com.college.erp.attendance.repository.AttendanceCorrectionRepository;
import com.college.erp.attendance.repository.AttendanceRecordRepository;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.support.AbstractIntegrationTest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * Attacks the Phase 3 invariants end to end against real PostgreSQL: one record per student per
 * lecture, whole-roster marking, corrections that keep history, role and record-level access, and
 * the deduplicated low-attendance flag.
 */
class AttendanceIntegrationTest extends AbstractIntegrationTest {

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
    private FacultySubjectAssignmentRepository facultySubjectAssignmentRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private EnrollmentRepository enrollmentRepository;

    @Autowired
    private AttendanceRecordRepository attendanceRecordRepository;

    @Autowired
    private AttendanceCorrectionRepository attendanceCorrectionRepository;

    @Autowired
    private AuditEntryRepository auditEntryRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    void markingIsOneShotAndTheStudentSeesThePercentages() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("mark", 2);
        long lectureId = scheduleLecture(adminToken, fixture);

        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");
        String body = records(fixture.students().get(0).getId(), "PRESENT",
                fixture.students().get(1).getId(), "ABSENT");

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.marked").value(true))
                .andExpect(jsonPath("$.data.entries.length()").value(2));

        assertThat(attendanceRecordRepository.countByLectureSessionId(lectureId)).isEqualTo(2);

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));

        String presentToken = login(fixture.students().get(0).getUser().getUsername(),
                "TestPassword123");
        mockMvc.perform(get("/api/v1/attendance/me")
                        .header("Authorization", bearer(presentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalSessions").value(1))
                .andExpect(jsonPath("$.data.attendedSessions").value(1))
                .andExpect(jsonPath("$.data.percentage").value(100.0))
                .andExpect(jsonPath("$.data.belowThreshold").value(false));

        String absentToken = login(fixture.students().get(1).getUser().getUsername(),
                "TestPassword123");
        mockMvc.perform(get("/api/v1/attendance/me")
                        .header("Authorization", bearer(absentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attendedSessions").value(0))
                .andExpect(jsonPath("$.data.belowThreshold").value(true))
                .andExpect(jsonPath("$.data.subjects[0].belowThreshold").value(true));
    }

    @Test
    void onlyTheAssignedFacultyMayMarkOrCorrect() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("access", 1);
        long lectureId = scheduleLecture(adminToken, fixture);
        String body = records(fixture.students().get(0).getId(), "PRESENT");

        UserAccount otherFaculty = createAccount(
                "other.faculty." + unique(), "FACULTY", AccountStatus.ACTIVE);
        String otherFacultyToken = login(otherFaculty.getUsername(), "TestPassword123");
        String assignedToken = login(fixture.faculty().getUsername(), "TestPassword123");
        String studentToken = login(fixture.students().get(0).getUser().getUsername(),
                "TestPassword123");

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(otherFacultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(studentToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(assignedToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        AttendanceRecord record =
                attendanceRecordRepository.findByLectureSessionId(lectureId).get(0);
        mockMvc.perform(patch("/api/v1/attendance/" + record.getId())
                        .header("Authorization", bearer(otherFacultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ABSENT\",\"reason\":\"Not my lecture\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/attendance/me")
                        .header("Authorization", bearer(otherFacultyToken)))
                .andExpect(status().isForbidden());
    }

    @Test
    void aCorrectionRequiresAReasonKeepsHistoryAndDoesNotDuplicateTheFlag() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("correct", 1);
        long lectureId = scheduleLecture(adminToken, fixture);
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");
        String studentToken = login(fixture.students().get(0).getUser().getUsername(),
                "TestPassword123");

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(fixture.students().get(0).getId(), "ABSENT")))
                .andExpect(status().isOk());

        AttendanceRecord record =
                attendanceRecordRepository.findByLectureSessionId(lectureId).get(0);
        long auditsBefore = auditEntryRepository.count();
        long notificationsAfterMarking = notificationRepository.count();

        mockMvc.perform(patch("/api/v1/attendance/" + record.getId())
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PRESENT\",\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_FAILED"));

        mockMvc.perform(patch("/api/v1/attendance/" + record.getId())
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PRESENT\",\"reason\":\"Present but unmarked\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PRESENT"));
        mockMvc.perform(patch("/api/v1/attendance/" + record.getId())
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ABSENT\",\"reason\":\"Reversed after review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ABSENT"));

        assertThat(attendanceCorrectionRepository.countByAttendanceRecordId(record.getId()))
                .isEqualTo(2);
        assertThat(auditEntryRepository.count()).isEqualTo(auditsBefore + 2);
        // The second ABSENT transition must not add a second unread flag.
        assertThat(notificationRepository.count()).isEqualTo(notificationsAfterMarking);
        // Scoped to this lecture: the suite shares one database, so a global count
        // would depend on test order.
        assertThat(attendanceRecordRepository.countByLectureSessionId(lectureId)).isEqualTo(1);

        mockMvc.perform(get("/api/v1/attendance/me")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.attendedSessions").value(0))
                .andExpect(jsonPath("$.data.belowThreshold").value(true));
    }

    @Test
    void anIncompleteOrForeignRosterIsRejectedAndWritesNothing() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("roster", 2);
        long lectureId = scheduleLecture(adminToken, fixture);
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(fixture.students().get(0).getId(), "PRESENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));

        // Enrolled in another section of the same batch: a real, ACTIVE student who is simply not
        // part of this lecture's roster, so the payload must be rejected rather than marked.
        Section otherSection = new Section();
        otherSection.setBatch(fixture.batch());
        otherSection.setName("Section other " + unique());
        otherSection.setSeatLimit(60);
        otherSection = sectionRepository.save(otherSection);
        Student foreignStudent = createStudent("foreign." + unique(), fixture, otherSection);
        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(
                                fixture.students().get(0).getId(), "PRESENT",
                                fixture.students().get(1).getId(), "PRESENT",
                                foreignStudent.getId(), "PRESENT")))
                .andExpect(status().isBadRequest());

        assertThat(attendanceRecordRepository.countByLectureSessionId(lectureId)).isZero();
    }

    @Test
    void schedulingRequiresAnAllocationAndAFreeSlot() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("schedule", 1);

        UserAccount unallocated = createAccount(
                "unallocated." + unique(), "FACULTY", AccountStatus.ACTIVE);
        String unallocatedBody = lectureBody(
                fixture, unallocated.getId(), LocalDate.of(2026, 11, 10));

        mockMvc.perform(post("/api/v1/lectures")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unallocatedBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"));

        scheduleLecture(adminToken, fixture);
        mockMvc.perform(post("/api/v1/lectures")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lectureBody(
                                fixture, fixture.faculty().getId(), LocalDate.of(2026, 11, 9))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message").value(
                        org.hamcrest.Matchers.containsString("already has a lecture")));
    }

    @Test
    void aPayloadThatRepeatsAStudentIsRejectedBeforeAnythingIsWritten() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("repeat", 2);
        long lectureId = scheduleLecture(adminToken, fixture);
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");

        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(
                                fixture.students().get(0).getId(), "PRESENT",
                                fixture.students().get(1).getId(), "PRESENT",
                                fixture.students().get(1).getId(), "ABSENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));

        assertThat(attendanceRecordRepository.countByLectureSessionId(lectureId)).isZero();
    }

    @Test
    void aCallerCanOnlySeeTheLecturesTheyOwn() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("scope", 1);
        Section otherSection = createSection(fixture.batch(), "Scope other " + unique());
        allocate(fixture.faculty(), fixture.subject(), fixture.year(), otherSection);

        UserAccount otherFaculty = createAccount(
                "faculty.other." + unique(), "FACULTY", AccountStatus.ACTIVE);
        allocate(otherFaculty, fixture.subject(), fixture.year(), otherSection);

        scheduleLecture(adminToken, fixture);
        scheduleLecture(adminToken, fixture, otherFaculty.getId(),
                otherSection, LocalDate.of(2026, 11, 10));

        // Faculty: a spoofed facultyUserId must not widen the result past their own lectures.
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");
        mockMvc.perform(get("/api/v1/lectures")
                        .param("subjectId", fixture.subject().getId().toString())
                        .param("facultyUserId", otherFaculty.getId().toString())
                        .header("Authorization", bearer(facultyToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].facultyUserId")
                        .value(fixture.faculty().getId().intValue()));

        // Student: the section filter belongs to the server, not to the query string.
        String studentToken = login(fixture.students().get(0).getUser().getUsername(),
                "TestPassword123");
        mockMvc.perform(get("/api/v1/lectures")
                        .param("subjectId", fixture.subject().getId().toString())
                        .param("sectionId", otherSection.getId().toString())
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].sectionId")
                        .value(fixture.section().getId().intValue()));

        UserAccount officer = createAccount(
                "officer." + unique(), "ADMISSION_OFFICER", AccountStatus.ACTIVE);
        mockMvc.perform(get("/api/v1/lectures")
                        .header("Authorization", bearer(login(officer.getUsername(),
                                "TestPassword123"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void aFacultyMemberCannotBeInTwoSectionsInTheSameSlot() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("clash", 1);
        Section otherSection = createSection(fixture.batch(), "Clash other " + unique());
        allocate(fixture.faculty(), fixture.subject(), fixture.year(), otherSection);

        scheduleLecture(adminToken, fixture, otherSection, LocalDate.of(2026, 11, 14));

        // Row lock: same faculty, same date and start time, different section.
        mockMvc.perform(post("/api/v1/lectures")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lectureBody(fixture, fixture.faculty().getId(),
                                LocalDate.of(2026, 11, 14))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"))
                .andExpect(jsonPath("$.error.message").value(
                        org.hamcrest.Matchers.containsString("already has a lecture")));
    }

    @Test
    void aReadLowAttendanceFlagDoesNotSuppressTheNextWarning() throws Exception {
        String adminToken = superAdminToken();
        Fixture fixture = seed("flag", 1);
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");
        long studentId = fixture.students().get(0).getId();
        String key = "LOW_ATTENDANCE:SUBJECT:" + fixture.subject().getId();

        markAttendance(facultyToken, scheduleLecture(adminToken, fixture), studentId, "ABSENT");
        assertThat(flags(key)).isEqualTo(1);
        assertThat(unreadFlags(key)).isEqualTo(1);

        // The user opens the flag; the partial index only guards unread rows, so a later drop
        // below the threshold must be able to raise a fresh warning.
        notificationRepository.findAll().stream()
                .filter((notification) -> key.equals(notification.getDedupeKey()))
                .forEach((notification) -> {
                    notification.setReadAt(java.time.Instant.now());
                    notificationRepository.save(notification);
                });

        markAttendance(facultyToken,
                scheduleLecture(adminToken, fixture, fixture.section(), LocalDate.of(2026, 11, 12)),
                studentId, "ABSENT");
        assertThat(flags(key)).isEqualTo(2);
        assertThat(unreadFlags(key)).isEqualTo(1);

        // A second subject keeps its own warning instead of sharing the first one's key.
        Subject secondSubject = createSubject(
                fixture.course(), "S2-" + unique(), "Second subject " + unique());
        allocate(fixture.faculty(), secondSubject, fixture.year(), fixture.section());
        markAttendance(facultyToken,
                scheduleLecture(adminToken, fixture, secondSubject, fixture.section(),
                        LocalDate.of(2026, 11, 13)),
                studentId, "ABSENT");
        assertThat(unreadFlags("LOW_ATTENDANCE:SUBJECT:" + secondSubject.getId())).isEqualTo(1);
    }

    /* ----------------------------------------------------------------- fixturing */

    private Fixture seed(String tag, int studentCount) {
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

        Course course = new Course();
        course.setProgram(program);
        course.setCode("C-" + suffix);
        course.setName("Course " + suffix);
        course.setSemesterCount(8);
        course = courseRepository.save(course);

        AcademicYear year = new AcademicYear();
        year.setCode("Y-" + suffix);
        year.setStartDate(LocalDate.of(2026, 7, 1));
        year.setEndDate(LocalDate.of(2027, 6, 30));
        year.setCurrent(false);
        year = academicYearRepository.save(year);

        Batch batch = new Batch();
        batch.setCourse(course);
        batch.setAcademicYear(year);
        batch.setName("Batch " + suffix);
        batch.setSeatLimit(60);
        batch = batchRepository.save(batch);

        Section section = createSection(batch, "Section " + tag);

        Subject subject = createSubject(course, "S-" + suffix, "Subject " + suffix);

        UserAccount faculty = createAccount(
                "faculty." + tag + "." + suffix, "FACULTY", AccountStatus.ACTIVE);
        allocate(faculty, subject, year, section);

        Fixture fixture = new Fixture(
                year, course, program, batch, section, subject, faculty, List.of());
        List<Student> students = new java.util.ArrayList<>();
        for (int index = 0; index < studentCount; index++) {
            students.add(createStudent("student." + tag + index + "." + suffix, fixture));
        }
        return fixture.withStudents(List.copyOf(students));
    }

    private Section createSection(Batch batch, String name) {
        Section section = new Section();
        section.setBatch(batch);
        section.setName(name);
        section.setSeatLimit(60);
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

    private void allocate(
            UserAccount faculty, Subject subject, AcademicYear year, Section section) {
        FacultySubjectAssignment assignment = new FacultySubjectAssignment();
        assignment.setFaculty(faculty);
        assignment.setSubject(subject);
        assignment.setAcademicYear(year);
        assignment.setSection(section);
        assignment.setActive(true);
        facultySubjectAssignmentRepository.save(assignment);
    }

    private Student createStudent(String username, Fixture fixture) {
        return createStudent(username, fixture, fixture.section());
    }

    private Student createStudent(String username, Fixture fixture, Section section) {
        UserAccount account = createAccount(username, "STUDENT", AccountStatus.ACTIVE);
        Student student = new Student();
        student.setUser(account);
        student.setEnrollmentNumber("STU-T-" + UUID.randomUUID().toString().substring(0, 10));
        student.setFullName(account.getFullName());
        student = studentRepository.save(student);

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setProgram(fixture.program());
        enrollment.setBatch(fixture.batch());
        enrollment.setSection(section);
        enrollment.setAcademicYear(fixture.year());
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollmentRepository.save(enrollment);
        return student;
    }

    private long scheduleLecture(String adminToken, Fixture fixture) throws Exception {
        return scheduleLecture(adminToken, fixture, fixture.faculty().getId(),
                fixture.section(), LocalDate.of(2026, 11, 9));
    }

    private long scheduleLecture(
            String adminToken, Fixture fixture, Section section, LocalDate date) throws Exception {
        return scheduleLecture(
                adminToken, fixture, fixture.faculty().getId(), section, date);
    }

    private long scheduleLecture(
            String adminToken, Fixture fixture, Subject subject, Section section, LocalDate date)
            throws Exception {
        String response = mockMvc.perform(post("/api/v1/lectures")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lectureBody(fixture, subject, fixture.faculty().getId(), date,
                                section)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private long scheduleLecture(
            String adminToken, Fixture fixture, long facultyUserId, Section section, LocalDate date)
            throws Exception {
        String response = mockMvc.perform(post("/api/v1/lectures")
                        .header("Authorization", bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(lectureBody(fixture, facultyUserId, date, section)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private void markAttendance(
            String facultyToken, long lectureId, long studentId, String status) throws Exception {
        mockMvc.perform(put("/api/v1/lectures/" + lectureId + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(studentId, status)))
                .andExpect(status().isOk());
    }

    private long flags(String dedupeKey) {
        return notificationRepository.findAll().stream()
                .filter((notification) -> dedupeKey.equals(notification.getDedupeKey()))
                .count();
    }

    private long unreadFlags(String dedupeKey) {
        return notificationRepository.findAll().stream()
                .filter((notification) -> dedupeKey.equals(notification.getDedupeKey()))
                .filter((notification) -> notification.getReadAt() == null)
                .count();
    }

    private String lectureBody(Fixture fixture, long facultyUserId, LocalDate date) {
        return lectureBody(fixture, fixture.subject(), facultyUserId, date, fixture.section());
    }

    private String lectureBody(
            Fixture fixture, long facultyUserId, LocalDate date, Section section) {
        return lectureBody(fixture, fixture.subject(), facultyUserId, date, section);
    }

    private String lectureBody(
            Fixture fixture, Subject subject, long facultyUserId, LocalDate date, Section section) {
        return "{\"subjectId\":" + subject.getId()
                + ",\"sectionId\":" + section.getId()
                + ",\"facultyUserId\":" + facultyUserId
                + ",\"sessionDate\":\"" + date + "\""
                + ",\"startTime\":\"10:00\",\"endTime\":\"11:00\",\"room\":\"Room 12\"}";
    }

    private static String records(Object... pairs) {
        StringBuilder body = new StringBuilder("{\"records\":[");
        for (int index = 0; index < pairs.length; index += 2) {
            if (index > 0) {
                body.append(',');
            }
            body.append("{\"studentId\":").append(pairs[index])
                    .append(",\"status\":\"").append(pairs[index + 1]).append("\"}");
        }
        return body.append("]}").toString();
    }

    private static String unique() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private record Fixture(
            AcademicYear year,
            Course course,
            Program program,
            Batch batch,
            Section section,
            Subject subject,
            UserAccount faculty,
            List<Student> students) {

        Fixture withStudents(List<Student> roster) {
            return new Fixture(
                    year, course, program, batch, section, subject, faculty, roster);
        }
    }
}
