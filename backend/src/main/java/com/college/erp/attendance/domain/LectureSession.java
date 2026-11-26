package com.college.erp.attendance.domain;

import com.college.erp.academic.domain.Section;
import com.college.erp.academic.domain.Subject;
import com.college.erp.common.domain.BaseEntity;
import com.college.erp.security.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One scheduled class: a subject taught by a faculty member to a section at a given date and time.
 *
 * <p>Attendance hangs off this row, so the subject, the section and the teacher are fixed once the
 * session exists; a wrong session is replaced, never edited in place.
 */
@Entity
@Table(name = "lecture_sessions")
@Getter
@Setter
@NoArgsConstructor
public class LectureSession extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subject_id", nullable = false)
    private Subject subject;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "section_id", nullable = false)
    private Section section;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "faculty_user_id", nullable = false)
    private UserAccount faculty;

    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(name = "room", nullable = false, length = 60)
    private String room;

    /**
     * The weekly slot this session was generated from, or null for a lecture scheduled by hand.
     * Kept as a plain identifier on purpose: the attendance module never reads timetable data, and
     * the foreign key is enforced by the schema.
     */
    @Column(name = "timetable_slot_id")
    private Long timetableSlotId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private LectureStatus status = LectureStatus.SCHEDULED;

    /** Why the class was called off; null unless the status is CANCELLED (enforced by a CHECK). */
    @Column(name = "cancelled_reason", length = 400)
    private String cancelledReason;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;
}
