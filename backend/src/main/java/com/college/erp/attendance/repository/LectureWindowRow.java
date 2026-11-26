package com.college.erp.attendance.repository;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A live session squeezed into a date window, with the identifiers generation needs to decide
 * whether a slot may create another one on that date.
 */
public interface LectureWindowRow {

    Long getId();

    LocalDate getSessionDate();

    LocalTime getStartTime();

    LocalTime getEndTime();

    String getRoom();

    Long getFacultyId();

    Long getSectionId();
}
