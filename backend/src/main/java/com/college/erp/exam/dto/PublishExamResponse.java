package com.college.erp.exam.dto;

/** Outcome of a publication: the header, the results released and the students notified. */
public record PublishExamResponse(
        ExamResponse exam,
        int resultsPublished,
        int studentsNotified) {
}
