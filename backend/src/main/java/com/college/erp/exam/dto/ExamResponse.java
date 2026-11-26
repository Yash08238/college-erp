package com.college.erp.exam.dto;

import com.college.erp.exam.domain.Exam;
import java.math.BigDecimal;
import java.time.Instant;

/** One exam as the lists and headers show it. */
public record ExamResponse(
        Long id,
        Long subjectId,
        String subjectCode,
        String subjectName,
        int credits,
        int semesterNumber,
        Long sectionId,
        String sectionName,
        String courseCode,
        String academicYearCode,
        String name,
        BigDecimal maxMarks,
        BigDecimal passMarks,
        boolean published,
        Instant publishedAt,
        long resultCount) {

    public static ExamResponse from(Exam exam, long resultCount) {
        return new ExamResponse(
                exam.getId(),
                exam.getSubject().getId(),
                exam.getSubject().getCode(),
                exam.getSubject().getName(),
                exam.getSubject().getCredits(),
                exam.getSubject().getSemesterNumber(),
                exam.getSection().getId(),
                exam.getSection().getName(),
                exam.getSection().getBatch().getCourse().getCode(),
                exam.getSection().getBatch().getAcademicYear().getCode(),
                exam.getName(),
                exam.getMaxMarks(),
                exam.getPassMarks(),
                exam.isPublished(),
                exam.getPublishedAt(),
                resultCount);
    }
}
