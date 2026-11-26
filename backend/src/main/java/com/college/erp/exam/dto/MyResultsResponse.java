package com.college.erp.exam.dto;

import java.util.List;

/** A student's own report card: published results only, grouped per semester. */
public record MyResultsResponse(
        Long studentId,
        String enrollmentNumber,
        String fullName,
        List<SemesterResultResponse> semesters) {
}
