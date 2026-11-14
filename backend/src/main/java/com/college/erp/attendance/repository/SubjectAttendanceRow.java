package com.college.erp.attendance.repository;

/** Projection of the per-subject attendance aggregate used by the report and the notifier. */
public interface SubjectAttendanceRow {

    Long getSubjectId();

    String getSubjectCode();

    String getSubjectName();

    long getTotal();

    long getAttended();
}
