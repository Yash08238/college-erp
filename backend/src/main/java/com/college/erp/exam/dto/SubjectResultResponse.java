package com.college.erp.exam.dto;

import com.college.erp.exam.domain.ExamResultStatus;
import java.math.BigDecimal;

/** One subject line of a student's report card, derived from a published result. */
public record SubjectResultResponse(
        Long examId,
        String examName,
        Long subjectId,
        String subjectCode,
        String subjectName,
        int credits,
        BigDecimal marksObtained,
        BigDecimal maxMarks,
        boolean absent,
        BigDecimal percentage,
        String grade,
        BigDecimal gradePoints,
        ExamResultStatus status) {
}
