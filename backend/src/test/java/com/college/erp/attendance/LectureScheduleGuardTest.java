package com.college.erp.attendance;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.repository.LectureOverlapRow;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.attendance.service.LectureScheduleGuard;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * The single overlap rule for real lectures: teacher, room and section, half-open so a class that
 * starts exactly when another ends is legal.
 */
@ExtendWith(MockitoExtension.class)
class LectureScheduleGuardTest {

    private static final LocalDate DATE = LocalDate.of(2026, 11, 9);
    private static final LocalTime START = LocalTime.of(11, 0);
    private static final LocalTime END = LocalTime.of(12, 0);
    private static final LocalTime PREVIOUS_START = LocalTime.of(10, 0);
    private static final LocalTime PREVIOUS_END = LocalTime.of(11, 0);

    @Mock
    private LectureSessionRepository lectureSessionRepository;

    private LectureScheduleGuard guard;

    @BeforeEach
    void setUp() {
        guard = new LectureScheduleGuard(lectureSessionRepository);
    }

    @Test
    void allowsAClassTheStartsWhenAnotherEnds() {
        Section section = section();
        UserAccount faculty = faculty();
        // A 10:00-11:00 class does not overlap 11:00-12:00, so every lookup comes back empty.
        when(lectureSessionRepository.findFacultyOverlaps(LectureStatus.SCHEDULED, faculty.getId(),
                DATE, START, END, -1L)).thenReturn(List.of());
        when(lectureSessionRepository.findRoomOverlaps(LectureStatus.SCHEDULED, "Room 12",
                DATE, START, END, -1L)).thenReturn(List.of());
        when(lectureSessionRepository.findSectionOverlaps(LectureStatus.SCHEDULED, section.getId(),
                DATE, START, END, -1L)).thenReturn(List.of());

        assertThatCode(() -> guard.requireNoConflict(
                section, faculty, "Room 12", DATE, START, END, null))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsATeacherWhoIsStillTeachingThePreviousClass() {
        UserAccount faculty = faculty();
        when(lectureSessionRepository.findFacultyOverlaps(LectureStatus.SCHEDULED, faculty.getId(),
                DATE, START, END, -1L))
                .thenReturn(List.of(row(50L, "CS101", "A", faculty.getFullName(),
                        "Room 9", PREVIOUS_START, LocalTime.of(11, 30))));

        assertThatThrownBy(() -> guard.requireNoConflict(
                section(), faculty, "Room 12", DATE, START, END, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Faculty " + faculty.getFullName())
                .hasMessageContaining("CS101 for section A")
                .hasMessageContaining("10:00-11:30")
                .hasMessageContaining("room Room 9");
    }

    @Test
    void rejectsARoomThatIsStillInUse() {
        UserAccount faculty = faculty();
        when(lectureSessionRepository.findFacultyOverlaps(LectureStatus.SCHEDULED, faculty.getId(),
                DATE, START, END, -1L)).thenReturn(List.of());
        when(lectureSessionRepository.findRoomOverlaps(LectureStatus.SCHEDULED, "Room 12",
                DATE, START, END, -1L))
                .thenReturn(List.of(row(51L, "CS102", "B", "Other Faculty",
                        "Room 12", PREVIOUS_START, LocalTime.of(11, 30))));

        assertThatThrownBy(() -> guard.requireNoConflict(
                section(), faculty, "Room 12", DATE, START, END, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Room 12 is already in use")
                .hasMessageContaining("CS102 for section B");
    }

    @Test
    void rejectsASectionThatAlreadyHasAClass() {
        Section section = section();
        UserAccount faculty = faculty();
        when(lectureSessionRepository.findFacultyOverlaps(LectureStatus.SCHEDULED, faculty.getId(),
                DATE, START, END, -1L)).thenReturn(List.of());
        when(lectureSessionRepository.findRoomOverlaps(LectureStatus.SCHEDULED, "Room 12",
                DATE, START, END, -1L)).thenReturn(List.of());
        when(lectureSessionRepository.findSectionOverlaps(LectureStatus.SCHEDULED, section.getId(),
                DATE, START, END, -1L))
                .thenReturn(List.of(row(52L, "CS103", "A", "Other Faculty",
                        "Room 7", PREVIOUS_START, LocalTime.of(11, 30))));

        assertThatThrownBy(() -> guard.requireNoConflict(
                section, faculty, "Room 12", DATE, START, END, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Section A already has a lecture");
    }

    @Test
    void excludesTheLectureBeingMovedSoItCannotCollideWithItself() {
        UserAccount faculty = faculty();
        when(lectureSessionRepository.findFacultyOverlaps(LectureStatus.SCHEDULED, faculty.getId(),
                DATE, START, END, 53L)).thenReturn(List.of());
        when(lectureSessionRepository.findRoomOverlaps(LectureStatus.SCHEDULED, "Room 12",
                DATE, START, END, 53L)).thenReturn(List.of());
        when(lectureSessionRepository.findSectionOverlaps(LectureStatus.SCHEDULED, 4L,
                DATE, START, END, 53L)).thenReturn(List.of());

        assertThatCode(() -> guard.requireNoConflict(
                section(), faculty, "Room 12", DATE, START, END, 53L))
                .doesNotThrowAnyException();
    }

    private static LectureOverlapRow row(
            Long id,
            String subjectCode,
            String sectionName,
            String facultyName,
            String room,
            LocalTime start,
            LocalTime end) {
        return new OverlapRow(id, DATE, start, end, room, subjectCode, sectionName, facultyName);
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

    /** Projection stand-in so the guard can be exercised without a database. */
    private record OverlapRow(
            Long id,
            LocalDate sessionDate,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            String subjectCode,
            String sectionName,
            String facultyName) implements LectureOverlapRow {

        @Override
        public Long getId() {
            return id;
        }

        @Override
        public LocalDate getSessionDate() {
            return sessionDate;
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
