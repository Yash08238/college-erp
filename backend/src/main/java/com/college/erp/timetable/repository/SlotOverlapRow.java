package com.college.erp.timetable.repository;

import java.time.LocalTime;

/**
 * The minimum a conflict message needs: which slot collided and who it belongs to.
 *
 * <p>Projection rather than entity so the overlap lookups never load a full object graph just to
 * build one sentence.
 */
public interface SlotOverlapRow {

    Long getId();

    Integer getDayOfWeek();

    LocalTime getStartTime();

    LocalTime getEndTime();

    String getRoom();

    String getSubjectCode();

    String getSectionName();

    String getFacultyName();
}
