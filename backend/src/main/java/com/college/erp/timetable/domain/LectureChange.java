package com.college.erp.timetable.domain;

import com.college.erp.attendance.domain.LectureSession;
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
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * History row for a lecture that was cancelled or moved.
 *
 * <p>The session row can only hold its current state, so this is where the previous date, time and
 * room stay readable after a reschedule, together with the reason given for the change. A row is
 * never updated once written.
 */
@Entity
@Table(name = "lecture_changes")
@Getter
@Setter
@NoArgsConstructor
public class LectureChange extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lecture_session_id", nullable = false)
    private LectureSession lectureSession;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", nullable = false, length = 16)
    private LectureChangeType changeType;

    @Column(name = "reason", nullable = false, length = 400)
    private String reason;

    @Column(name = "previous_date")
    private LocalDate previousDate;

    @Column(name = "previous_start_time")
    private LocalTime previousStartTime;

    @Column(name = "previous_end_time")
    private LocalTime previousEndTime;

    @Column(name = "previous_room", length = 60)
    private String previousRoom;

    @Column(name = "new_date")
    private LocalDate newDate;

    @Column(name = "new_start_time")
    private LocalTime newStartTime;

    @Column(name = "new_end_time")
    private LocalTime newEndTime;

    @Column(name = "new_room", length = 60)
    private String newRoom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private UserAccount actor;
}
