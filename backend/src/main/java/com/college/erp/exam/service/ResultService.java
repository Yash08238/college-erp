package com.college.erp.exam.service;

import com.college.erp.admission.domain.Student;
import com.college.erp.attendance.service.StudentContext;
import com.college.erp.exam.domain.ExamResult;
import com.college.erp.exam.domain.ExamResultStatus;
import com.college.erp.exam.dto.MyResultsResponse;
import com.college.erp.exam.dto.SemesterResultResponse;
import com.college.erp.exam.dto.SubjectResultResponse;
import com.college.erp.exam.repository.ExamResultRepository;
import com.college.erp.security.AppUserDetails;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The student's own report card.
 *
 * <p>Only published exams are read; the filter is part of the query, so no caller can widen it.
 * Results are grouped by the subject's semester number rather than by the student's current
 * section, which keeps a transferred student's older semesters visible.
 */
@Service
@Transactional(readOnly = true)
public class ResultService {

    private static final int GPA_SCALE = 2;

    private final StudentContext studentContext;
    private final ExamResultRepository examResultRepository;

    public ResultService(StudentContext studentContext, ExamResultRepository examResultRepository) {
        this.studentContext = studentContext;
        this.examResultRepository = examResultRepository;
    }

    public MyResultsResponse myResults(AppUserDetails principal) {
        Student student = studentContext.requireByUserId(principal.getId());
        List<ExamResult> results = examResultRepository.findPublishedByStudentId(student.getId());

        Map<Integer, List<ExamResult>> bySemester = new TreeMap<>();
        for (ExamResult result : results) {
            bySemester.computeIfAbsent(
                    result.getExam().getSubject().getSemesterNumber(),
                    number -> new ArrayList<>()).add(result);
        }
        List<SemesterResultResponse> semesters = bySemester.entrySet().stream()
                .map(entry -> toSemester(entry.getKey(), entry.getValue()))
                .toList();
        return new MyResultsResponse(
                student.getId(), student.getEnrollmentNumber(), student.getFullName(), semesters);
    }

    private SemesterResultResponse toSemester(int semesterNumber, List<ExamResult> results) {
        int creditsTotal = 0;
        int creditsEarned = 0;
        BigDecimal gpaCredits = BigDecimal.ZERO;
        BigDecimal weightedPoints = BigDecimal.ZERO;
        List<SubjectResultResponse> subjects = new ArrayList<>();

        for (ExamResult result : results) {
            int credits = result.getExam().getSubject().getCredits();
            creditsTotal += credits;
            if (result.getStatus() == ExamResultStatus.PASS) {
                creditsEarned += credits;
            }
            BigDecimal creditWeight = BigDecimal.valueOf(credits);
            gpaCredits = gpaCredits.add(creditWeight);
            weightedPoints = weightedPoints.add(result.getGradePoints().multiply(creditWeight));
            subjects.add(toSubject(result));
        }

        BigDecimal gpa = gpaCredits.signum() == 0
                ? BigDecimal.ZERO.setScale(GPA_SCALE, RoundingMode.UNNECESSARY)
                : weightedPoints.divide(gpaCredits, GPA_SCALE, RoundingMode.HALF_UP);
        return new SemesterResultResponse(
                semesterNumber, creditsTotal, creditsEarned, gpa, List.copyOf(subjects));
    }

    private static SubjectResultResponse toSubject(ExamResult result) {
        return new SubjectResultResponse(
                result.getExam().getId(),
                result.getExam().getName(),
                result.getExam().getSubject().getId(),
                result.getExam().getSubject().getCode(),
                result.getExam().getSubject().getName(),
                result.getExam().getSubject().getCredits(),
                result.getMarksObtained(),
                result.getExam().getMaxMarks(),
                result.isAbsent(),
                result.isAbsent()
                        ? null
                        : ExamGrading.percentage(
                                result.getMarksObtained(), result.getExam().getMaxMarks()),
                result.getGrade(),
                result.getGradePoints(),
                result.getStatus());
    }
}
