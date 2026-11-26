package com.college.erp.timetable.repository;

import com.college.erp.timetable.domain.TimetableSlot;
import com.college.erp.timetable.domain.TimetableStatus;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TimetableSlotRepository extends JpaRepository<TimetableSlot, Long> {

    /** Grid order: Monday first, earliest class first. */
    @EntityGraph(attributePaths = {"subject", "faculty"})
    List<TimetableSlot> findByTimetableIdOrderByDayOfWeekAscStartTimeAsc(Long timetableId);

    /**
     * A faculty member's own schedule across sections. Only published weeks: a draft is not a
     * commitment, and teachers must not plan around one.
     */
    @EntityGraph(attributePaths = {
            "subject", "faculty", "timetable", "timetable.section",
            "timetable.section.batch", "timetable.section.batch.course",
            "timetable.section.batch.academicYear"})
    @Query("""
            select s from TimetableSlot s
            where s.faculty.id = :facultyUserId and s.timetable.status = :status
            order by s.dayOfWeek asc, s.startTime asc
            """)
    List<TimetableSlot> findByFacultyIdAndTimetableStatus(
            @Param("facultyUserId") Long facultyUserId,
            @Param("status") TimetableStatus status);

    /** Scoping guard: a slot id from another timetable must read as "not found", never as editable. */
    Optional<TimetableSlot> findByIdAndTimetableId(Long id, Long timetableId);

    long countByTimetableId(Long timetableId);

    /** Slot counts for a whole page in one query instead of one count per row. */
    @Query("""
            select s.timetable.id as timetableId, count(s) as slotCount
            from TimetableSlot s
            where s.timetable.id in :timetableIds
            group by s.timetable.id
            """)
    List<TimetableSlotCount> countByTimetableIds(@Param("timetableIds") List<Long> timetableIds);

    /**
     * Teacher collision. Overlap is half-open - {@code existing.start < end AND existing.end > start}
     * - so a 10:00-11:00 class and an 11:00-12:00 class do not collide.
     *
     * <p>{@code excludeId} is the slot being updated (or -1 when creating), so a slot never conflicts
     * with itself.
     */
    @Query("""
            select s.id as id, s.dayOfWeek as dayOfWeek, s.startTime as startTime,
                   s.endTime as endTime, s.room as room, sub.code as subjectCode,
                   sec.name as sectionName, f.fullName as facultyName
            from TimetableSlot s
            join s.subject sub
            join s.faculty f
            join s.timetable t
            join t.section sec
            where f.id = :facultyUserId
              and s.dayOfWeek = :dayOfWeek
              and s.startTime < :endTime
              and s.endTime > :startTime
              and s.id <> :excludeId
            order by s.startTime asc
            """)
    List<SlotOverlapRow> findFacultyOverlaps(
            @Param("facultyUserId") Long facultyUserId,
            @Param("dayOfWeek") int dayOfWeek,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId);

    @Query("""
            select s.id as id, s.dayOfWeek as dayOfWeek, s.startTime as startTime,
                   s.endTime as endTime, s.room as room, sub.code as subjectCode,
                   sec.name as sectionName, f.fullName as facultyName
            from TimetableSlot s
            join s.subject sub
            join s.faculty f
            join s.timetable t
            join t.section sec
            where s.room = :room
              and s.dayOfWeek = :dayOfWeek
              and s.startTime < :endTime
              and s.endTime > :startTime
              and s.id <> :excludeId
            order by s.startTime asc
            """)
    List<SlotOverlapRow> findRoomOverlaps(
            @Param("room") String room,
            @Param("dayOfWeek") int dayOfWeek,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId);

    @Query("""
            select s.id as id, s.dayOfWeek as dayOfWeek, s.startTime as startTime,
                   s.endTime as endTime, s.room as room, sub.code as subjectCode,
                   sec.name as sectionName, f.fullName as facultyName
            from TimetableSlot s
            join s.subject sub
            join s.faculty f
            join s.timetable t
            join t.section sec
            where sec.id = :sectionId
              and s.dayOfWeek = :dayOfWeek
              and s.startTime < :endTime
              and s.endTime > :startTime
              and s.id <> :excludeId
            order by s.startTime asc
            """)
    List<SlotOverlapRow> findSectionOverlaps(
            @Param("sectionId") Long sectionId,
            @Param("dayOfWeek") int dayOfWeek,
            @Param("startTime") LocalTime startTime,
            @Param("endTime") LocalTime endTime,
            @Param("excludeId") Long excludeId);
}
