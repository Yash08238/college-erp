package com.college.erp.exam.dto;

import com.college.erp.exam.domain.ExamResultStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * One student on an exam sheet.
 *
 * <p>{@code resultId} is null until marks are entered; after that it is what a correction targets.
 * Absent students carry no marks and zero points.
 */
public record ExamRosterEntryResponse(
        Long studentId,
        String enrollmentNumber,
        String fullName,
        Long resultId,
        BigDecimal marksObtained,
        boolean absent,
        BigDecimal percentage,
        String grade,
        BigDecimal gradePoints,
        ExamResultStatus status,
        String enteredByName,
        Instant enteredAt) {
}
