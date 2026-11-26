package com.college.erp.timetable.repository;

/** Slot count for one timetable; lets a list page render counts without a query per row. */
public interface TimetableSlotCount {

    Long getTimetableId();

    long getSlotCount();
}
