package com.college.erp.timetable.dto;

import jakarta.validation.constraints.NotNull;

/** Creates the single weekly timetable of a section. */
public record TimetableRequest(@NotNull Long sectionId) {
}
