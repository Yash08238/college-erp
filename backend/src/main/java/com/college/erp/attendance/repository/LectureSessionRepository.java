package com.college.erp.attendance.repository;

import com.college.erp.attendance.domain.LectureSession;
import com.college.erp.attendance.domain.LectureStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LectureSessionRepository
        extends JpaRepository<LectureSession, Long>, JpaSpecificationExecutor<LectureSession> {

    /**
     * Row lock used by attendance marking: two concurrent markings of the same lecture serialise
     * here, so the loser's "already marked" check is real instead of a pre-check race.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from LectureSession l where l.id = :id")
    Optional<LectureSession> findByIdForUpdate(@Param("id") Long id);

    /** List query with the labels the response needs, so rows cost one query. */
    @Override
    @EntityGraph(attributePaths = {"subject", "section", "section.batch", "faculty"})
    Page<LectureSession> findAll(Specification<LectureSession> specification, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"subject", "section", "section.batch", "faculty"})
    Optional<LectureSession> findById(Long id);

    /*
     * Conflict lookups. Overlap is half-open (start < other.end AND end > other.start), so
     * back-to-back classes are legal. Only SCHEDULED rows block a slot; a cancelled lecture frees
     * its time. `excludeId` is the row being rescheduled (-1 when creating).
     */

    @Query("""
            select l.id as id, l.sessionDate as sessionDate, l.startTime as startTime,
                   l.endTime as endTime, l.room as room, sub.code as subjectCode,
                   sec.name as sectionName, f.fullName as facultyName
            from LectureSession l
            join l.subject sub
            join l.section sec
            join l.faculty f
            where l.status = :scheduled
              and l.sessionDate = :sessionDate
              and l.startTime < :endTime
              and l.endTime > :startTime
              and l.id <> :excludeId
              and f.id = :facultyUserId
            order by l.startTime asc
            """)
    List<LectureOverlapRow> findFacultyOverlaps(
            @Param("scheduled") LectureStatus scheduled,
            @Param("facultyUserId") Long facultyUserId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId);

    @Query("""
            select l.id as id, l.sessionDate as sessionDate, l.startTime as startTime,
                   l.endTime as endTime, l.room as room, sub.code as subjectCode,
                   sec.name as sectionName, f.fullName as facultyName
            from LectureSession l
            join l.subject sub
            join l.section sec
            join l.faculty f
            where l.status = :scheduled
              and l.sessionDate = :sessionDate
              and l.startTime < :endTime
              and l.endTime > :startTime
              and l.id <> :excludeId
              and l.room = :room
            order by l.startTime asc
            """)
    List<LectureOverlapRow> findRoomOverlaps(
            @Param("scheduled") LectureStatus scheduled,
            @Param("room") String room,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId);

    @Query("""
            select l.id as id, l.sessionDate as sessionDate, l.startTime as startTime,
                   l.endTime as endTime, l.room as room, sub.code as subjectCode,
                   sec.name as sectionName, f.fullName as facultyName
            from LectureSession l
            join l.subject sub
            join l.section sec
            join l.faculty f
            where l.status = :scheduled
              and l.sessionDate = :sessionDate
              and l.startTime < :endTime
              and l.endTime > :startTime
              and l.id <> :excludeId
              and sec.id = :sectionId
            order by l.startTime asc
            """)
    List<LectureOverlapRow> findSectionOverlaps(
            @Param("scheduled") LectureStatus scheduled,
            @Param("sectionId") Long sectionId,
            @Param("sessionDate") LocalDate sessionDate,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId);

    /**
     * Live sessions in a date window that touch this section, one of its teachers or one of its
     * rooms. Publishing uses it once to avoid creating a session on a date that is already taken.
     */
    @Query("""
            select l.id as id, l.sessionDate as sessionDate, l.startTime as startTime,
                   l.endTime as endTime, l.room as room, f.id as facultyId, sec.id as sectionId
            from LectureSession l
            join l.faculty f
            join l.section sec
            where l.status = :scheduled
              and l.sessionDate between :from and :to
              and (sec.id = :sectionId or f.id in :facultyUserIds or l.room in :rooms)
            """)
    List<LectureWindowRow> findScheduledInWindow(
            @Param("scheduled") LectureStatus scheduled,
            @Param("from") LocalDate from,
            @Param("to") LocalDate to,
            @Param("sectionId") Long sectionId,
            @Param("facultyUserIds") List<Long> facultyUserIds,
            @Param("rooms") List<String> rooms);
}
