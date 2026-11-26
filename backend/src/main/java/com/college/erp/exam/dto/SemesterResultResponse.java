package com.college.erp.exam.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * One semester of a report card.
 *
 * <p>{@code creditsTotal} counts every subject with a published result, absent ones included,
 * while {@code creditsEarned} counts only passed subjects. The GPA is weighted by credits, so a
 * four-credit subject moves it four times as much as a one-credit subject.
 */
public record SemesterResultResponse(
        int semesterNumber,
        int creditsTotal,
        int creditsEarned,
        BigDecimal gpa,
        List<SubjectResultResponse> subjects) {
}
