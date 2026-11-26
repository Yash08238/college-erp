package com.college.erp.timetable.domain;

import com.college.erp.academic.domain.Subject;
import com.college.erp.common.domain.BaseEntity;
import com.college.erp.security.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One recurring class in a weekly pattern: subject, teacher, room and a day/time band.
 *
 * <p>Overlap is never expressed here. The database only refuses two slots of the same section
 * starting at the same minute; the real rule (half-open interval overlap across every timetable for
 * the teacher, the room and the section) lives in {@code TimetableConflictChecker} because it spans
 * rows in other sections.
 */
@Entity
@Table(name = "timetable_slots")
@Getter
@Setter
@NoArgsConstructor
public class TimetableSlot extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "timetable_id", nullable = false)
    private Timetable timetable;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "faculty_user_id", nullable = false)
    private UserAccount faculty;

    /** ISO-8601 day number: 1 = Monday, 7 = Sunday. */
    @Column(name = "day_of_week", nullable = false)
    private int dayOfWeek;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "room", nullable = false, length = 60)
    private String room;
}
