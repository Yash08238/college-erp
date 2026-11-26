package com.college.erp.attendance.repository;

import java.time.LocalDate;
import java.time.LocalTime;

/** What a lecture conflict message needs: the colliding session and its labels. */
public interface LectureOverlapRow {

    Long getId();

    LocalDate getSessionDate();

    LocalTime getStartTime();

    LocalTime getEndTime();

    String getRoom();

    String getSubjectCode();

    String getSectionName();

    String getFacultyName();
}
