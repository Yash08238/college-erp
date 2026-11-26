package com.college.erp.timetable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.support.AbstractIntegrationTest;
import com.college.erp.timetable.repository.LectureChangeRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/**
 * Attacks the Phase 5 invariants end to end against real PostgreSQL: the three conflict dimensions
 * across sections, back-to-back acceptance, publish-once generation, and the cancellation rules.
 *
 * <p>The academic year is built around "today" so publishing always has a window to materialise,
 * whatever day CI runs on.
 */
class TimetableIntegrationTest extends AbstractIntegrationTest {

    private static final int SLOT_DAY = DayOfWeek.MONDAY.getValue();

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
    private LectureSessionRepository lectureSessionRepository;

    @Autowired
    private LectureChangeRepository lectureChangeRepository;

    @Test
    void aStudentSeesNothingUntilTheWeekIsPublishedThenSeesTheGeneratedLectures() throws Exception {
        Fixture fixture = seed("publish");
        String coordinator = coordinatorToken();
        String studentToken = login(
                fixture.students().get(0).getUser().getUsername(), "TestPassword123");

        mockMvc.perform(get("/api/v1/timetables/mine")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.audience").value("STUDENT"))
                .andExpect(jsonPath("$.data.published").value(false))
                .andExpect(jsonPath("$.data.slots.length()").value(0));

        long timetableId = createTimetable(coordinator, fixture.section());
        addSlot(coordinator, timetableId, fixture.subject(), fixture.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 101");

        mockMvc.perform(get("/api/v1/timetables/mine")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.published").value(false))
                .andExpect(jsonPath("$.data.slots.length()").value(0));

        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/publish")
                        .header("Authorization", bearer(coordinator)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.slotCount").value(1))
                .andExpect(jsonPath("$.data.generatedSessions").value(
                        Matchers.greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/v1/timetables/mine")
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.published").value(true))
                .andExpect(jsonPath("$.data.slots.length()").value(1))
                .andExpect(jsonPath("$.data.slots[0].dayName").value("Monday"))
                .andExpect(jsonPath("$.data.slots[0].facultyName")
                        .value(fixture.faculty().getFullName()));

        long generated = lectureSessionRepository
                .findScheduledInWindow(LectureStatus.SCHEDULED,
                        LocalDate.now().minusDays(1), LocalDate.now().plusMonths(6),
                        fixture.section().getId(), List.of(fixture.faculty().getId()),
                        List.of("Room 101"))
                .size();
        assertThat(generated).isPositive();

        mockMvc.perform(get("/api/v1/lectures")
                        .param("sectionId", fixture.section().getId().toString())
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(generated));
    }

    @Test
    void aStudentCannotReadAnotherSectionsTimetable() throws Exception {
        Fixture mine = seed("mine");
        Fixture other = seed("other");
        String coordinator = coordinatorToken();

        long myTimetable = createTimetable(coordinator, mine.section());
        addSlot(coordinator, myTimetable, mine.subject(), mine.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 201");
        publish(coordinator, myTimetable);

        long otherTimetable = createTimetable(coordinator, other.section());
        addSlot(coordinator, otherTimetable, other.subject(), other.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 202");
        publish(coordinator, otherTimetable);

        String studentToken = login(
                mine.students().get(0).getUser().getUsername(), "TestPassword123");
        mockMvc.perform(get("/api/v1/timetables/" + otherTimetable)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/timetables/" + myTimetable)
                        .header("Authorization", bearer(studentToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slots.length()").value(1));
    }

    @Test
    void aFacultyMemberOnlySeesTheirOwnClasses() throws Exception {
        Fixture fixture = seed("faculty");
        Subject second = createSubject(fixture.course(), "S2-" + unique());
        UserAccount otherFaculty = createAccount(
                "faculty.other." + unique(), "FACULTY", AccountStatus.ACTIVE);
        allocate(otherFaculty, second, fixture.year(), fixture.section());

        String coordinator = coordinatorToken();
        long timetableId = createTimetable(coordinator, fixture.section());
        addSlot(coordinator, timetableId, fixture.subject(), fixture.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 301");
        addSlot(coordinator, timetableId, second, otherFaculty, 2, "12:00", "13:00", "Room 302");
        publish(coordinator, timetableId);

        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");
        mockMvc.perform(get("/api/v1/timetables/mine")
                        .header("Authorization", bearer(facultyToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.audience").value("FACULTY"))
                .andExpect(jsonPath("$.data.slots.length()").value(1))
                .andExpect(jsonPath("$.data.slots[0].facultyUserId")
                        .value(fixture.faculty().getId().intValue()));

        mockMvc.perform(get("/api/v1/timetables/" + timetableId)
                        .header("Authorization", bearer(facultyToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.slots.length()").value(1))
                .andExpect(jsonPath("$.data.timetable.slotCount").value(2));
    }

    @Test
    void onlyTheCoordinatorOrAnAdminMayBuildAPlan() throws Exception {
        Fixture fixture = seed("rbac");
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");
        String studentToken = login(
                fixture.students().get(0).getUser().getUsername(), "TestPassword123");
        UserAccount officer = createAccount(
                "officer." + unique(), "ADMISSION_OFFICER", AccountStatus.ACTIVE);
        String officerToken = login(officer.getUsername(), "TestPassword123");
        String body = "{\"sectionId\":" + fixture.section().getId() + "}";

        for (String token : List.of(facultyToken, studentToken, officerToken)) {
            mockMvc.perform(post("/api/v1/timetables")
                            .header("Authorization", bearer(token))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/timetables/1/slots")
                            .header("Authorization", bearer(token))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(slotBody(fixture.subject(), fixture.faculty(), SLOT_DAY,
                                    "10:00", "11:00", "Room 1")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/timetables/1/publish")
                            .header("Authorization", bearer(token)))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(post("/api/v1/timetables")
                        .header("Authorization", bearer(superAdminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
    }

    @Test
    void aTeacherCannotBeInTwoSectionsOnTheSameDayAndTime() throws Exception {
        Fixture first = seed("clash-first");
        Subject shared = createSubject(first.course(), "SH-" + unique());
        Section secondSection = createSection(first.batch(), "Second " + unique());
        allocate(first.faculty(), shared, first.year(), secondSection);

        String coordinator = coordinatorToken();
        long firstTimetable = createTimetable(coordinator, first.section());
        addSlot(coordinator, firstTimetable, first.subject(), first.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 401");

        long secondTimetable = createTimetable(coordinator, secondSection);
        mockMvc.perform(post("/api/v1/timetables/" + secondTimetable + "/slots")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotBody(shared, first.faculty(), SLOT_DAY,
                                "10:30", "11:30", "Room 402")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"))
                .andExpect(jsonPath("$.error.message")
                        .value(Matchers.containsString(first.section().getName())));
    }

    @Test
    void aRoomAndASectionCannotBeDoubleBookedButBackToBackClassesAreFine() throws Exception {
        Fixture fixture = seed("room");
        Subject second = createSubject(fixture.course(), "S2-" + unique());
        UserAccount otherFaculty = createAccount(
                "faculty.other." + unique(), "FACULTY", AccountStatus.ACTIVE);
        allocate(otherFaculty, second, fixture.year(), fixture.section());

        String coordinator = coordinatorToken();
        long timetableId = createTimetable(coordinator, fixture.section());
        addSlot(coordinator, timetableId, fixture.subject(), fixture.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 501");

        // Same room, overlapping band, different teacher and subject.
        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/slots")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotBody(second, otherFaculty, SLOT_DAY, "10:30", "11:30",
                                "Room 501")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message")
                        .value(Matchers.containsString("Room 501")));

        // Same section, overlapping band, other room and teacher.
        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/slots")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotBody(second, otherFaculty, SLOT_DAY, "10:45", "11:45",
                                "Room 502")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.message")
                        .value(Matchers.containsString("Section " + fixture.section().getName())));

        // Back-to-back: starts exactly when the first ends.
        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/slots")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotBody(second, otherFaculty, SLOT_DAY, "11:00", "12:00",
                                "Room 501")))
                .andExpect(status().isCreated());
    }

    @Test
    void publishingTwiceIsRejectedAndGeneratesOnce() throws Exception {
        Fixture fixture = seed("republish");
        String coordinator = coordinatorToken();
        long timetableId = createTimetable(coordinator, fixture.section());
        addSlot(coordinator, timetableId, fixture.subject(), fixture.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 601");
        long firstCount = publish(coordinator, timetableId);

        long afterFirst = lectureSessionRepository.count();
        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/publish")
                        .header("Authorization", bearer(coordinator)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
        assertThat(firstCount).isPositive();
        assertThat(lectureSessionRepository.count()).isEqualTo(afterFirst);

        // The week is frozen once published: slot edits are refused, not silently ignored.
        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/slots")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotBody(fixture.subject(), fixture.faculty(), 2,
                                "09:00", "10:00", "Room 602")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"));
    }

    @Test
    void aRescheduleIsAuditedVisibleAndRejectedWhenItClashes() throws Exception {
        Fixture fixture = seed("reschedule");
        String coordinator = coordinatorToken();
        long timetableId = createTimetable(coordinator, fixture.section());
        addSlot(coordinator, timetableId, fixture.subject(), fixture.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 701");
        publish(coordinator, timetableId);

        List<Long> lectures = lectureIds(coordinator, fixture.section().getId(),
                fixture.subject().getId());
        long lectureId = lectures.get(0);

        mockMvc.perform(post("/api/v1/lectures/" + lectureId + "/reschedule")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionDate\":\"" + LocalDate.now().plusDays(2)
                                + "\",\"startTime\":\"15:00\",\"endTime\":\"16:00\","
                                + "\"room\":\"Room 702\",\"reason\":\"Maintenance\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.room").value("Room 702"))
                .andExpect(jsonPath("$.data.status").value("SCHEDULED"));

        mockMvc.perform(get("/api/v1/lectures/" + lectureId + "/changes")
                        .header("Authorization", bearer(coordinator)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].changeType").value("RESCHEDULED"))
                .andExpect(jsonPath("$.data[0].reason").value("Maintenance"))
                .andExpect(jsonPath("$.data[0].previousRoom").value("Room 701"))
                .andExpect(jsonPath("$.data[0].newRoom").value("Room 702"));

        // A second lecture on the same day makes the teacher busy even in another room.
        String clashDate = LocalDate.now().plusDays(2).toString();
        long blocking = createLecture(fixture, clashDate, "17:00", "18:00", "Room 703");

        mockMvc.perform(post("/api/v1/lectures/" + lectureId + "/reschedule")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionDate\":\"" + clashDate
                                + "\",\"startTime\":\"17:30\",\"endTime\":\"18:30\","
                                + "\"room\":\"Room 704\",\"reason\":\"Clash test\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"))
                .andExpect(jsonPath("$.error.message")
                        .value(Matchers.containsString("already has a lecture")));

        // Cancelling the blocking class frees its band, so the same move then succeeds.
        mockMvc.perform(post("/api/v1/lectures/" + blocking + "/cancel")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Double booked\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/lectures/" + lectureId + "/reschedule")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionDate\":\"" + clashDate
                                + "\",\"startTime\":\"17:30\",\"endTime\":\"18:30\","
                                + "\"room\":\"Room 704\",\"reason\":\"Clash test\"}"))
                .andExpect(status().isOk());

        assertThat(lectureChangeRepository
                .findByLectureSessionIdOrderByCreatedAtDesc(lectureId)).hasSize(2);
    }

    @Test
    void cancellingIsRefusedOnceAttendanceIsMarkedAndACancelledLectureCannotBeMarked()
            throws Exception {
        Fixture fixture = seed("cancel");
        String coordinator = coordinatorToken();
        long timetableId = createTimetable(coordinator, fixture.section());
        addSlot(coordinator, timetableId, fixture.subject(), fixture.faculty(), SLOT_DAY,
                "10:00", "11:00", "Room 801");
        publish(coordinator, timetableId);

        List<Long> lectures = lectureIds(coordinator, fixture.section().getId(),
                fixture.subject().getId());
        assertThat(lectures).hasSizeGreaterThanOrEqualTo(2);
        long toCancel = lectures.get(0);
        long toMark = lectures.get(1);
        String facultyToken = login(fixture.faculty().getUsername(), "TestPassword123");

        mockMvc.perform(post("/api/v1/lectures/" + toCancel + "/cancel")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  Faculty on leave  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelledReason").value("Faculty on leave"));

        mockMvc.perform(post("/api/v1/lectures/" + toCancel + "/cancel")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Again\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/lectures/" + toCancel + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(fixture.students().get(0).getId(), "PRESENT")))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/v1/lectures/" + toMark + "/attendance")
                        .header("Authorization", bearer(facultyToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(records(fixture.students().get(0).getId(), "PRESENT")))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/lectures/" + toMark + "/cancel")
                        .header("Authorization", bearer(coordinator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Too late\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("BUSINESS_RULE_VIOLATION"));
    }

    /* ----------------------------------------------------------------- fixturing */

    private long createTimetable(String token, Section section) throws Exception {
        String response = mockMvc.perform(post("/api/v1/timetables")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sectionId\":" + section.getId() + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private void addSlot(
            String token,
            long timetableId,
            Subject subject,
            UserAccount faculty,
            int dayOfWeek,
            String start,
            String end,
            String room) throws Exception {
        mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/slots")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slotBody(subject, faculty, dayOfWeek, start, end, room)))
                .andExpect(status().isCreated());
    }

    private long publish(String token, long timetableId) throws Exception {
        String response = mockMvc.perform(post("/api/v1/timetables/" + timetableId + "/publish")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("generatedSessions").asLong();
    }

    private List<Long> lectureIds(String token, Long sectionId, Long subjectId) throws Exception {
        String response = mockMvc.perform(get("/api/v1/lectures")
                        .param("sectionId", sectionId.toString())
                        .param("subjectId", subjectId.toString())
                        .param("size", "50")
                        .header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Long> ids = new java.util.ArrayList<>();
        objectMapper.readTree(response).path("data").path("content")
                .forEach(node -> ids.add(node.path("id").asLong()));
        assertThat(ids).isNotEmpty();
        return ids;
    }

    private long createLecture(Fixture fixture, String date, String start, String end, String room)
            throws Exception {
        String response = mockMvc.perform(post("/api/v1/lectures")
                        .header("Authorization", bearer(superAdminToken()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectId\":" + fixture.subject().getId()
                                + ",\"sectionId\":" + fixture.section().getId()
                                + ",\"facultyUserId\":" + fixture.faculty().getId()
                                + ",\"sessionDate\":\"" + date + "\""
                                + ",\"startTime\":\"" + start + "\",\"endTime\":\"" + end + "\""
                                + ",\"room\":\"" + room + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).path("data").path("id").asLong();
    }

    private String coordinatorToken() throws Exception {
        UserAccount coordinator = createAccount(
                "coordinator." + unique(), "TIMETABLE_COORDINATOR", AccountStatus.ACTIVE);
        return login(coordinator.getUsername(), "TestPassword123");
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

        // Built around today so publishing always has a window inside the academic year.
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

        Section section = createSection(batch, "Section " + tag);
        Subject subject = createSubject(course, "S-" + suffix);

        UserAccount faculty = createAccount(
                "faculty." + tag + "." + suffix, "FACULTY", AccountStatus.ACTIVE);
        allocate(faculty, subject, year, section);

        UserAccount studentAccount = createAccount(
                "student." + tag + "." + suffix, "STUDENT", AccountStatus.ACTIVE);
        Student student = new Student();
        student.setUser(studentAccount);
        student.setEnrollmentNumber("STU-TT-" + suffix);
        student.setFullName(studentAccount.getFullName());
        student = studentRepository.save(student);

        Enrollment enrollment = new Enrollment();
        enrollment.setStudent(student);
        enrollment.setProgram(program);
        enrollment.setBatch(batch);
        enrollment.setSection(section);
        enrollment.setAcademicYear(year);
        enrollment.setStatus(EnrollmentStatus.ACTIVE);
        enrollmentRepository.save(enrollment);

        return new Fixture(year, course, program, batch, section, subject, faculty,
                List.of(student));
    }

    private Section createSection(Batch batch, String name) {
        Section section = new Section();
        section.setBatch(batch);
        section.setName(name);
        section.setSeatLimit(60);
        return sectionRepository.save(section);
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

    private static String slotBody(
            Subject subject,
            UserAccount faculty,
            int dayOfWeek,
            String start,
            String end,
            String room) {
        return "{\"subjectId\":" + subject.getId()
                + ",\"facultyUserId\":" + faculty.getId()
                + ",\"dayOfWeek\":" + dayOfWeek
                + ",\"startTime\":\"" + start + "\""
                + ",\"endTime\":\"" + end + "\""
                + ",\"room\":\"" + room + "\"}";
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
    }
}
