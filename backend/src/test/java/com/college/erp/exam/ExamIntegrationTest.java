package com.college.erp.exam;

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
import com.college.erp.admission.repository.EnrollmentRepository;
import com.college.erp.admission.repository.StudentRepository;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.support.AbstractIntegrationTest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * Attacks the Phase 6 invariants end to end against real PostgreSQL: publication gates the student
 * view, a correction keeps the previous marks, only the allocated faculty may mark, and the
 * database constraints accept exactly what the service writes.
 */
class ExamIntegrationTest extends AbstractIntegrationTest {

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

    @Test
    void marksStayHiddenUntilPublicationThenAppearOnTheReportCard() throws Exception {
        Fixture fixture = seed("publish");
        String admin = superAdminToken();
        String faculty = login(fixture.faculty().getUsername(), "TestPassword123");
        String student = login(
                fixture.students().get(0).getUser().getUsername(), "TestPassword123");

        long examId = createExam(admin, fixture, "Mid term", "50", "20");

        mockMvc.perform(get("/api/v1/exams/" + examId)
                        .header("Authorization", bearer(faculty)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.marksEntered").value(false))
                .andExpect(jsonPath("$.data.entries.length()").value(2))
                .andExpect(jsonPath("$.data.entries[0].resultId").value(Matchers.nullValue()));

        enterMarks(faculty, examId, fixture, "45", "12");

        mockMvc.perform(get("/api/v1/results/me")
                        .header("Authorization", bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.semesters.length()").value(0));

        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.resultsPublished").value(2))
                .andExpect(jsonPath("$.data.studentsNotified").value(2));

        mockMvc.perform(get("/api/v1/results/me")
                        .header("Authorization", bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.semesters.length()").value(1))
                .andExpect(jsonPath("$.data.semesters[0].semesterNumber").value(1))
                .andExpect(jsonPath("$.data.semesters[0].gpa").value(10.0))
                .andExpect(jsonPath("$.data.semesters[0].subjects[0].subjectCode")
                        .value(fixture.subject().getCode()))
                .andExpect(jsonPath("$.data.semesters[0].subjects[0].grade").value("O"))
                .andExpect(jsonPath("$.data.semesters[0].subjects[0].status").value("PASS"));
    }

    @Test
    void aFacultyMemberWithoutTheAllocationCannotReadMarkOrCorrect() throws Exception {
        Fixture fixture = seed("foreign");
        String admin = superAdminToken();
        UserAccount otherFaculty = createAccount(
                "faculty.other." + unique(), "FACULTY", AccountStatus.ACTIVE);
        Subject otherSubject = createSubject(fixture.course(), "S-OTHER-" + unique());
        allocate(otherFaculty, otherSubject, fixture.year(), fixture.section());
        long examId = createExam(admin, fixture, "Mid term", "50", "20");
        String intruder = login(otherFaculty.getUsername(), "TestPassword123");

        mockMvc.perform(get("/api/v1/exams/" + examId)
                        .header("Authorization", bearer(intruder)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/exams/" + examId + "/results")
                        .header("Authorization", bearer(intruder))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(marksBody(fixture, "40", "40")))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/exams/" + examId + "/results/1")
                        .header("Authorization", bearer(intruder))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"absent\":false,\"marks\":41,\"reason\":\"Nope\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void aStudentAndTheAdminCannotEnterMarksAndOnlyTheAdminPublishes() throws Exception {
        Fixture fixture = seed("rbac");
        String admin = superAdminToken();
        String faculty = login(fixture.faculty().getUsername(), "TestPassword123");
        String student = login(
                fixture.students().get(0).getUser().getUsername(), "TestPassword123");

        mockMvc.perform(post("/api/v1/exams")
                        .header("Authorization", bearer(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examBody(fixture, "Student exam", "50", "20")))
                .andExpect(status().isForbidden());

        long examId = createExam(admin, fixture, "Mid term", "50", "20");

        mockMvc.perform(put("/api/v1/exams/" + examId + "/results")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(marksBody(fixture, "40", "40")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish")
                        .header("Authorization", bearer(faculty)))
                .andExpect(status().isForbidden());
    }

    @Test
    void aDuplicateExamNameIsAConflict() throws Exception {
        Fixture fixture = seed("duplicate");
        String admin = superAdminToken();
        createExam(admin, fixture, "Mid term", "50", "20");

        mockMvc.perform(post("/api/v1/exams")
                        .header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examBody(fixture, "mid TERM", "100", "40")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void aSecondEntryAndASecondPublishAreRejected() throws Exception {
        Fixture fixture = seed("twice");
        String admin = superAdminToken();
        String faculty = login(fixture.faculty().getUsername(), "TestPassword123");
        long examId = createExam(admin, fixture, "Mid term", "50", "20");
        enterMarks(faculty, examId, fixture, "45", "12");

        mockMvc.perform(put("/api/v1/exams/" + examId + "/results")
                        .header("Authorization", bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(marksBody(fixture, "40", "40")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message")
                        .value(Matchers.containsString("already entered")));

        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    void anIncompleteSheetIsRejectedBeforeItCanBePublished() throws Exception {
        Fixture fixture = seed("incomplete");
        String admin = superAdminToken();
        String faculty = login(fixture.faculty().getUsername(), "TestPassword123");
        long examId = createExam(admin, fixture, "Mid term", "50", "20");

        mockMvc.perform(put("/api/v1/exams/" + examId + "/results")
                        .header("Authorization", bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"results\":[{\"studentId\":" + fixture.students().get(0).getId()
                                + ",\"absent\":false,\"marks\":40}]}"))
                .andExpect(status().isBadRequest());

        // A complete sheet is the only way in, so the refusal above is the boundary itself.
        enterMarks(faculty, examId, fixture, "45", "12");
        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());
    }

    @Test
    void aCorrectionAfterPublicationChangesTheCardAndKeepsTheHistory() throws Exception {
        Fixture fixture = seed("correct");
        String admin = superAdminToken();
        String faculty = login(fixture.faculty().getUsername(), "TestPassword123");
        String student = login(
                fixture.students().get(0).getUser().getUsername(), "TestPassword123");
        long examId = createExam(admin, fixture, "Mid term", "50", "20");
        enterMarks(faculty, examId, fixture, "45", "12");
        mockMvc.perform(post("/api/v1/exams/" + examId + "/publish")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk());

        long resultId = resultIdFor(faculty, examId, fixture.students().get(0).getId());
        mockMvc.perform(patch("/api/v1/exams/" + examId + "/results/" + resultId)
                        .header("Authorization", bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"absent\":false,\"marks\":30,\"reason\":\"Answer key fix\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.grade").value("B+"))
                .andExpect(jsonPath("$.data.marksObtained").value(30.0));

        mockMvc.perform(get("/api/v1/exams/" + examId + "/corrections")
                        .header("Authorization", bearer(faculty)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].previousMarks").value(45.0))
                .andExpect(jsonPath("$.data[0].newMarks").value(30.0))
                .andExpect(jsonPath("$.data[0].reason").value("Answer key fix"));

        mockMvc.perform(get("/api/v1/results/me")
                        .header("Authorization", bearer(student)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.semesters[0].subjects[0].marksObtained").value(30.0))
                .andExpect(jsonPath("$.data.semesters[0].subjects[0].grade").value("B+"));
    }

    @Test
    void marksAboveTheMaximumAreRejectedAtTheBoundary() throws Exception {
        Fixture fixture = seed("bounds");
        String admin = superAdminToken();
        String faculty = login(fixture.faculty().getUsername(), "TestPassword123");
        long examId = createExam(admin, fixture, "Mid term", "50", "20");

        mockMvc.perform(put("/api/v1/exams/" + examId + "/results")
                        .header("Authorization", bearer(faculty))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(marksBody(fixture, "50.01", "40")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.message")
                        .value(Matchers.containsString("exceed the maximum")));
    }

    /* ----------------------------------------------------------------- fixturing */

    private long createExam(
            String token, Fixture fixture, String name, String max, String pass) throws Exception {
        String response = mockMvc.perform(post("/api/v1/exams")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(examBody(fixture, name, max, pass)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private void enterMarks(
            String token, long examId, Fixture fixture, String first, String second)
            throws Exception {
        mockMvc.perform(put("/api/v1/exams/" + examId + "/results")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(marksBody(fixture, first, second)))
                .andExpect(status().isOk());
    }

    private long resultIdFor(String token, long examId, long studentId) throws Exception {
        String response = mockMvc.perform(get("/api/v1/exams/" + examId)
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (var entry : objectMapper.readTree(response).path("data").path("entries")) {
            if (entry.path("studentId").asLong() == studentId) {
                return entry.path("resultId").asLong();
            }
        }
        throw new IllegalStateException("No marks entry for student " + studentId);
    }

    private static String examBody(
            Fixture fixture, String name, String max, String pass) {
        return "{\"subjectId\":" + fixture.subject().getId()
                + ",\"sectionId\":" + fixture.section().getId()
                + ",\"name\":\"" + name + "\""
                + ",\"maxMarks\":" + max
                + ",\"passMarks\":" + pass + "}";
    }

    private static String marksBody(Fixture fixture, String first, String second) {
        return "{\"results\":["
                + "{\"studentId\":" + fixture.students().get(0).getId()
                + ",\"absent\":false,\"marks\":" + first + "},"
                + "{\"studentId\":" + fixture.students().get(1).getId()
                + ",\"absent\":false,\"marks\":" + second + "}]}";
    }

    private Fixture seed(String tag) {
        String suffix = unique();
        LocalDate today = LocalDate.now();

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
        year.setStartDate(today.minusMonths(3));
        year.setEndDate(today.plusMonths(9));
        year.setCurrent(false);
        year = academicYearRepository.save(year);

        Batch batch = new Batch();
        batch.setCourse(course);
        batch.setAcademicYear(year);
        batch.setName("Batch " + suffix);
        batch.setSeatLimit(60);
        batch = batchRepository.save(batch);

        Section section = new Section();
        section.setBatch(batch);
        section.setName("Section " + tag);
        section.setSeatLimit(60);
        section = sectionRepository.save(section);

        Subject subject = createSubject(course, "S-" + suffix);

        UserAccount faculty = createAccount(
                "faculty." + tag + "." + suffix, "FACULTY", AccountStatus.ACTIVE);
        allocate(faculty, subject, year, section);

        Student first = createStudent(program, batch, section, year, "STU-E1-" + suffix, tag);
        Student second = createStudent(program, batch, section, year, "STU-E2-" + suffix, tag);

        return new Fixture(year, course, program, batch, section, subject, faculty,
                List.of(first, second));
    }

    private Student createStudent(
            Program program,
            Batch batch,
            Section section,
            AcademicYear year,
            String enrollmentNumber,
            String tag) {
        UserAccount account = createAccount(
                "student." + tag + "." + enrollmentNumber.toLowerCase() + "." + unique(),
                "STUDENT",
                AccountStatus.ACTIVE);
        Student student = new Student();
        student.setUser(account);
        student.setEnrollmentNumber(enrollmentNumber);
        student.setFullName(account.getFullName());
        student = studentRepository.save(student);

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setProgram(program);
        enrollment.setBatch(batch);
        enrollment.setSection(section);
        enrollment.setAcademicYear(year);
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollmentRepository.save(enrollment);
        return student;
    }

    private Subject createSubject(Course course, String code) {
        Subject subject = new Subject();
        subject.setCourse(course);
        subject.setCode(code);
        subject.setName("Subject " + code);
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
    }
}
