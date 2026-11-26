package com.college.erp.timetable;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.timetable.repository.SlotOverlapRow;
import com.college.erp.timetable.repository.TimetableSlotRepository;
import com.college.erp.timetable.service.TimetableConflictChecker;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Weekly-slot conflicts across every timetable: teacher, room and student group, each reported in
 * its own words, with the slot being edited excluded from its own check.
 */
@ExtendWith(MockitoExtension.class)
class TimetableConflictCheckerTest {

    private static final int MONDAY = 1;
    private static final LocalTime START = LocalTime.of(11, 0);
    private static final LocalTime END = LocalTime.of(12, 0);

    @Mock
    private TimetableSlotRepository timetableSlotRepository;

    private TimetableConflictChecker checker;

    @BeforeEach
    void setUp() {
        checker = new TimetableConflictChecker(timetableSlotRepository);
    }

    @Test
    void allowsABackToBackSlot() {
        when(timetableSlotRepository.findFacultyOverlaps(7L, MONDAY, START, END, -1L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findRoomOverlaps("Room 12", MONDAY, START, END, -1L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findSectionOverlaps(4L, MONDAY, START, END, -1L))
                .thenReturn(List.of());

        assertThatCode(() -> checker.requireNoConflict(
                section(), faculty(), "Room 12", MONDAY, START, END, null))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsATeacherWhoAlreadyTeachesThen() {
        UserAccount faculty = faculty();
        when(timetableSlotRepository.findFacultyOverlaps(faculty.getId(), MONDAY, START, END, -1L))
                .thenReturn(List.of(row("CS101", "B", faculty.getFullName(), "Room 3",
                        LocalTime.of(10, 30), END)));

        assertThatThrownBy(() -> checker.requireNoConflict(
                section(), faculty, "Room 12", MONDAY, START, END, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Faculty " + faculty.getFullName() + " already teaches")
                .hasMessageContaining("CS101 with section B")
                .hasMessageContaining("Monday 10:30-12:00");
    }

    @Test
    void rejectsARoomThatIsAlreadyTaken() {
        when(timetableSlotRepository.findFacultyOverlaps(7L, MONDAY, START, END, -1L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findRoomOverlaps("Room 12", MONDAY, START, END, -1L))
                .thenReturn(List.of(row("CS102", "C", "Other Faculty", "Room 12",
                        START, LocalTime.of(11, 30))));

        assertThatThrownBy(() -> checker.requireNoConflict(
                section(), faculty(), "Room 12", MONDAY, START, END, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Room 12 is already used by CS102 with section C")
                .hasMessageContaining("Monday 11:00-11:30");
    }

    @Test
    void rejectsASectionThatAlreadyHasAClass() {
        when(timetableSlotRepository.findFacultyOverlaps(7L, MONDAY, START, END, -1L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findRoomOverlaps("Room 12", MONDAY, START, END, -1L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findSectionOverlaps(4L, MONDAY, START, END, -1L))
                .thenReturn(List.of(row("CS103", "A", "Other Faculty", "Room 8",
                        START, LocalTime.of(11, 30))));

        assertThatThrownBy(() -> checker.requireNoConflict(
                section(), faculty(), "Room 12", MONDAY, START, END, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Section A already has CS103 with section A");
    }

    @Test
    void excludesTheSlotBeingEditedSoItDoesNotCollideWithItself() {
        when(timetableSlotRepository.findFacultyOverlaps(7L, MONDAY, START, END, 88L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findRoomOverlaps("Room 12", MONDAY, START, END, 88L))
                .thenReturn(List.of());
        when(timetableSlotRepository.findSectionOverlaps(4L, MONDAY, START, END, 88L))
                .thenReturn(List.of());

        assertThatCode(() -> checker.requireNoConflict(
                section(), faculty(), "Room 12", MONDAY, START, END, 88L))
                .doesNotThrowAnyException();
    }

    private static SlotOverlapRow row(
            String subjectCode,
            String sectionName,
            String facultyName,
            String room,
            LocalTime start,
            LocalTime end) {
        return new OverlapRow(1L, MONDAY, start, end, room, subjectCode, sectionName, facultyName);
    }

    private static Section section() {
        Course course = new Course();
        course.setId(1L);
        course.setCode("BTECH");
        course.setName("B.Tech");

        AcademicYear year = new AcademicYear();
        year.setId(9L);
        year.setCode("2026-2027");
        year.setStartDate(LocalDate.of(2026, 7, 1));
        year.setEndDate(LocalDate.of(2027, 6, 30));

        Batch batch = new Batch();
        batch.setId(6L);
        batch.setName("2026-2030");
        batch.setCourse(course);
        batch.setAcademicYear(year);
        batch.setSeatLimit(60);

        Section section = new Section();
        section.setId(4L);
        section.setName("A");
        section.setBatch(batch);
        section.setSeatLimit(30);
        section.setActive(true);
        return section;
    }

    private static UserAccount faculty() {
        Role role = new Role();
        role.setCode(RoleCode.FACULTY.name());
        role.setName(RoleCode.FACULTY.displayName());

        UserAccount account = new UserAccount();
        account.setId(7L);
        account.setUsername("faculty7");
        account.setEmail("faculty7@test.local");
        account.setFullName("Faculty 7");
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    /** Projection stand-in so the checker can be exercised without a database. */
    private record OverlapRow(
            Long id,
            Integer dayOfWeek,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            String subjectCode,
            String sectionName,
            String facultyName) implements SlotOverlapRow {

        @Override
        public Long getId() {
            return id;
        }

        @Override
        public Integer getDayOfWeek() {
            return dayOfWeek;
        }

        @Override
        public LocalTime getStartTime() {
            return startTime;
        }

        @Override
        public LocalTime getEndTime() {
            return endTime;
        }

        @Override
        public String getRoom() {
            return room;
        }

        @Override
        public String getSubjectCode() {
            return subjectCode;
        }

        @Override
        public String getSectionName() {
            return sectionName;
        }

        @Override
        public String getFacultyName() {
            return facultyName;
        }
    }
}
