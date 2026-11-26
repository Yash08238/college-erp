package com.college.erp.timetable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.college.erp.academic.domain.AcademicYear;
import com.college.erp.academic.domain.Batch;
import com.college.erp.academic.domain.Course;
import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.admission.service.AuditRecorder;
import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.domain.LectureStatus;
import com.college.erp.attendance.repository.LectureSessionRepository;
import com.college.erp.attendance.repository.LectureWindowRow;
import com.college.erp.common.exception.BusinessRuleException;
import com.college.erp.common.exception.ConflictException;
import com.college.erp.common.exception.ResourceNotFoundException;
import com.college.erp.common.locking.TimetableWriteLock;
import com.college.erp.config.TimetableProperties;
import com.college.erp.security.domain.AccountStatus;
import com.college.erp.security.domain.Role;
import com.college.erp.security.domain.RoleCode;
import com.college.erp.security.domain.UserAccount;
import com.college.erp.security.repository.UserAccountRepository;
import com.college.erp.timetable.domain.Timetable;
import com.college.erp.timetable.domain.TimetableSlot;
import com.college.erp.timetable.domain.TimetableStatus;
import com.college.erp.timetable.dto.PublishResultResponse;
import com.college.erp.timetable.repository.TimetableRepository;
import com.college.erp.timetable.repository.TimetableSlotRepository;
import com.college.erp.timetable.service.ScheduleNotifier;
import com.college.erp.timetable.service.TimetablePublishService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Publishing is one transaction: generate the bounded window, flip the header, notify, audit. These
 * tests pin the clock so the generated dates are exact instead of "whenever the suite runs".
 */
@ExtendWith(MockitoExtension.class)
class TimetablePublishServiceTest {

    /** A Monday, so it matches the slot below. */
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-16T06:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate WINDOW_START = LocalDate.of(2026, 11, 16);
    private static final LocalDate WINDOW_END = LocalDate.of(2026, 11, 30);
    private static final LocalTime START = LocalTime.of(10, 0);
    private static final LocalTime END = LocalTime.of(11, 0);
    private static final String ROOM = "Room 12";

    @Mock
    private TimetableRepository timetableRepository;

    @Mock
    private TimetableSlotRepository timetableSlotRepository;

    @Mock
    private LectureSessionRepository lectureSessionRepository;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private TimetableWriteLock writeLock;

    @Mock
    private ScheduleNotifier notifier;

    @Mock
    private AuditRecorder auditRecorder;

    private TimetablePublishService publishService;

    @BeforeEach
    void setUp() {
        publishService = new TimetablePublishService(
                timetableRepository,
                timetableSlotRepository,
                lectureSessionRepository,
                userAccountRepository,
                writeLock,
                notifier,
                auditRecorder,
                new TimetableProperties(2),
                CLOCK);
    }

    @Test
    void publishGeneratesOneSessionPerMatchingWeekdayInTheWindow() {
        Section section = section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30));
        Timetable timetable = timetable(section);
        TimetableSlot slot = slot(timetable);
        UserAccount publisher = account(1L, RoleCode.TIMETABLE_COORDINATOR);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot));
        when(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, WINDOW_START, WINDOW_END, 4L,
                List.of(7L), List.of(ROOM)))
                .thenReturn(List.of());
        when(userAccountRepository.findById(1L)).thenReturn(Optional.of(publisher));
        when(notifier.notifySectionStudents(any(), anyString(), anyString())).thenReturn(2);

        PublishResultResponse result = publishService.publish(30L, 1L);

        assertThat(result.status()).isEqualTo(TimetableStatus.PUBLISHED);
        assertThat(result.publishedAt()).isEqualTo(CLOCK.instant());
        assertThat(result.slotCount()).isEqualTo(1);
        assertThat(result.generatedSessions()).isEqualTo(3);
        assertThat(result.skippedSessions()).isZero();
        assertThat(result.windowStart()).isEqualTo(WINDOW_START);
        assertThat(result.windowEnd()).isEqualTo(WINDOW_END);

        ArgumentCaptor<List<LectureSession>> saved = ArgumentCaptor.captor();
        verify(lectureSessionRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(3);
        assertThat(saved.getValue().stream().map(LectureSession::getSessionDate).toList())
                .containsExactly(
                        LocalDate.of(2026, 11, 16),
                        LocalDate.of(2026, 11, 23),
                        LocalDate.of(2026, 11, 30));
        assertThat(saved.getValue()).allSatisfy(session -> {
            assertThat(session.getSection().getId()).isEqualTo(4L);
            assertThat(session.getFaculty().getId()).isEqualTo(7L);
            assertThat(session.getRoom()).isEqualTo(ROOM);
            assertThat(session.getStartTime()).isEqualTo(START);
            assertThat(session.getStatus()).isEqualTo(LectureStatus.SCHEDULED);
            assertThat(session.getTimetableSlotId()).isEqualTo(55L);
        });
    }

    @Test
    void publishSkipsADateTheSectionAlreadyHasALectureOn() {
        Section section = section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30));
        Timetable timetable = timetable(section);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot(timetable)));
        when(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, WINDOW_START, WINDOW_END, 4L,
                List.of(7L), List.of(ROOM)))
                .thenReturn(List.of(row(LocalDate.of(2026, 11, 23), START, END, ROOM, 7L, 4L)));
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));

        PublishResultResponse result = publishService.publish(30L, 1L);

        assertThat(result.generatedSessions()).isEqualTo(2);
        assertThat(result.skippedSessions()).isEqualTo(1);
    }

    @Test
    void publishSkipsADateTheTeacherOrRoomIsBusyOn() {
        Section section = section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30));
        Timetable timetable = timetable(section);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot(timetable)));
        // Same teacher, other section, different room: still a clash for the teacher.
        when(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, WINDOW_START, WINDOW_END, 4L,
                List.of(7L), List.of(ROOM)))
                .thenReturn(List.of(row(
                        LocalDate.of(2026, 11, 16), START, END, "Room 9", 7L, 77L)));
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));

        PublishResultResponse result = publishService.publish(30L, 1L);

        assertThat(result.generatedSessions()).isEqualTo(2);
        assertThat(result.skippedSessions()).isEqualTo(1);
    }

    @Test
    void publishAcceptsAClassThatOnlyTouchesTheOccupiedOne() {
        Section section = section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30));
        Timetable timetable = timetable(section);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot(timetable)));
        // 09:00-10:00 in the same room ends exactly when the slot starts: half-open, so legal.
        when(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, WINDOW_START, WINDOW_END, 4L,
                List.of(7L), List.of(ROOM)))
                .thenReturn(List.of(row(
                        LocalDate.of(2026, 11, 16), LocalTime.of(9, 0), START, ROOM, 7L, 4L)));
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));

        PublishResultResponse result = publishService.publish(30L, 1L);

        assertThat(result.generatedSessions()).isEqualTo(3);
        assertThat(result.skippedSessions()).isZero();
    }

    @Test
    void publishNotifiesTheStudentsAndEveryTeacherAndAuditsTheCounts() {
        Section section = section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30));
        Timetable timetable = timetable(section);
        TimetableSlot slot = slot(timetable);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot));
        when(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, WINDOW_START, WINDOW_END, 4L,
                List.of(7L), List.of(ROOM)))
                .thenReturn(List.of());
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));
        when(notifier.notifySectionStudents(any(), anyString(), anyString())).thenReturn(2);

        publishService.publish(30L, 1L);

        verify(notifier).notifySectionStudents(eq(section), eq("Timetable published"),
                contains("1 weekly class(es)"));
        verify(notifier).notify(eq(slot.getFaculty()), eq("Teaching schedule published"),
                contains("1 weekly class(es)"));
        verify(auditRecorder).record(eq(1L), eq("TIMETABLE_PUBLISHED"), eq("TIMETABLE"), eq(30L),
                contains("generated=3"));
        verify(writeLock).acquire();
    }

    @Test
    void publishRejectsATimetableThatIsAlreadyPublished() {
        Timetable timetable = timetable(section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30)));
        timetable.setStatus(TimetableStatus.PUBLISHED);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));

        assertThatThrownBy(() -> publishService.publish(30L, 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already published");
        verify(lectureSessionRepository, never()).saveAll(any());
    }

    @Test
    void publishRejectsATimetableWithoutSlots() {
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(
                timetable(section(LocalDate.of(2026, 7, 1), LocalDate.of(2027, 6, 30)))));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of());

        assertThatThrownBy(() -> publishService.publish(30L, 1L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no timetable slots");
        verify(lectureSessionRepository, never()).saveAll(any());
    }

    @Test
    void publishReportsAMissingTimetableAsNotFound() {
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> publishService.publish(30L, 1L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("30");
    }

    @Test
    void publishClipsTheWindowToTheAcademicYearEnd() {
        Timetable timetable = timetable(section(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 11, 20)));
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot(timetable)));
        when(lectureSessionRepository.findScheduledInWindow(
                LectureStatus.SCHEDULED, WINDOW_START, LocalDate.of(2026, 11, 20), 4L,
                List.of(7L), List.of(ROOM)))
                .thenReturn(List.of());
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));

        PublishResultResponse result = publishService.publish(30L, 1L);

        assertThat(result.windowEnd()).isEqualTo(LocalDate.of(2026, 11, 20));
        assertThat(result.generatedSessions()).isEqualTo(1);
    }

    @Test
    void publishGeneratesNothingWhenTheAcademicYearHasNotStarted() {
        Section section = section(LocalDate.of(2027, 7, 1), LocalDate.of(2028, 6, 30));
        Timetable timetable = timetable(section);
        when(timetableRepository.findByIdForUpdate(30L)).thenReturn(Optional.of(timetable));
        when(timetableSlotRepository.findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(30L))
                .thenReturn(List.of(slot(timetable)));
        when(userAccountRepository.findById(1L))
                .thenReturn(Optional.of(account(1L, RoleCode.TIMETABLE_COORDINATOR)));
        when(notifier.notifySectionStudents(any(), anyString(), anyString())).thenReturn(0);

        PublishResultResponse result = publishService.publish(30L, 1L);

        assertThat(result.generatedSessions()).isZero();
        assertThat(result.skippedSessions()).isZero();
        verify(lectureSessionRepository, never()).saveAll(any());
    }

    private static Timetable timetable(Section section) {
        Timetable timetable = new Timetable();
        timetable.setId(30L);
        timetable.setSection(section);
        timetable.setStatus(TimetableStatus.DRAFT);
        return timetable;
    }

    private static TimetableSlot slot(Timetable timetable) {
        TimetableSlot slot = new TimetableSlot();
        slot.setId(55L);
        slot.setTimetable(timetable);
        slot.setSubject(subject());
        slot.setFaculty(account(7L, RoleCode.FACULTY));
        slot.setDayOfWeek(1);
        slot.setStartTime(START);
        slot.setEndTime(END);
        slot.setRoom(ROOM);
        return slot;
    }

    private static LectureWindowRow row(
            LocalDate date, LocalTime start, LocalTime end, String room, Long facultyId,
            Long sectionId) {
        return new WindowRow(null, date, start, end, room, facultyId, sectionId);
    }

    private static Section section(LocalDate yearStart, LocalDate yearEnd) {
        AcademicYear year = new AcademicYear();
        year.setId(9L);
        year.setCode("AY");
        year.setStartDate(yearStart);
        year.setEndDate(yearEnd);

        Course course = new Course();
        course.setId(1L);
        course.setCode("BTECH");
        course.setName("B.Tech");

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

    private static Subject subject() {
        Subject subject = new Subject();
        subject.setId(3L);
        subject.setCode("CS101");
        subject.setName("Data Structures");
        subject.setCredits(4);
        subject.setSemesterNumber(1);
        subject.setActive(true);
        return subject;
    }

    private static UserAccount account(Long id, RoleCode roleCode) {
        Role role = new Role();
        role.setCode(roleCode.name());
        role.setName(roleCode.displayName());

        UserAccount account = new UserAccount();
        account.setId(id);
        account.setUsername("user" + id);
        account.setEmail("user" + id + "@test.local");
        account.setFullName(RoleCode.FACULTY == roleCode ? "Faculty " + id : "User " + id);
        account.setPasswordHash("irrelevant");
        account.setRole(role);
        account.setStatus(AccountStatus.ACTIVE);
        return account;
    }

    /** Projection stand-in for a session already in the window. */
    private record WindowRow(
            Long id,
            LocalDate sessionDate,
            LocalTime startTime,
            LocalTime endTime,
            String room,
            Long facultyId,
            Long sectionId) implements LectureWindowRow {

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
        public Long getFacultyId() {
            return facultyId;
        }

        @Override
        public Long getSectionId() {
            return sectionId;
        }
    }
}
