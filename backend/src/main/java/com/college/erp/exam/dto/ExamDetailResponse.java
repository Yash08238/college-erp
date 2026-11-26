package com.college.erp.exam.dto;

import java.util.List;

/** Exam header plus the whole section's sheet, entered or still blank. */
public record ExamDetailResponse(
        ExamResponse exam,
        boolean marksEntered,
        List<ExamRosterEntryResponse> entries) {
}
