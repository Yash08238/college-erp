package com.college.erp.exam.repository;

/** Count of results per exam, used to label a page of exams in one query instead of N. */
public interface ExamResultCount {

    Long getExamId();

    long getTotal();
}
