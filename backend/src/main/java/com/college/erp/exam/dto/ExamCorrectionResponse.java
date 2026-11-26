package com.college.erp.exam.dto;

import com.college.erp.exam.domain.ExamResultCorrection;
import com.college.erp.exam.domain.ExamResultStatus;
import java.math.BigDecimal;
import java.time.Instant;

/** One immutable history row of a marks change. */
public record ExamCorrectionResponse(
        Long id,
        Long resultId,
        String enrollmentNumber,
        String studentName,
        BigDecimal previousMarks,
        BigDecimal newMarks,
        boolean previousAbsent,
        boolean newAbsent,
        String previousGrade,
        String newGrade,
        ExamResultStatus previousStatus,
        ExamResultStatus newStatus,
        String reason,
        String correctedByName,
        Instant correctedAt) {

    public static ExamCorrectionResponse from(ExamResultCorrection correction) {
        return new ExamCorrectionResponse(
                correction.getId(),
                correction.getExamResult().getId(),
                correction.getExamResult().getStudent().getEnrollmentNumber(),
                correction.getExamResult().getStudent().getFullName(),
                correction.getPreviousMarks(),
                correction.getNewMarks(),
                correction.isPreviousAbsent(),
                correction.isNewAbsent(),
                correction.getPreviousGrade(),
                correction.getNewGrade(),
                correction.getPreviousStatus(),
                correction.getNewStatus(),
                correction.getReason(),
                correction.getCorrectedBy().getFullName(),
                correction.getCorrectedAt());
    }
}
