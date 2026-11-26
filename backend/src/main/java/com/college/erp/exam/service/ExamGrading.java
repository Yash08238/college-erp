package com.college.erp.exam.service;

import com.college.erp.config.ExamGradingProperties;
import com.college.erp.config.ExamGradingProperties.GradeBand;
import com.college.erp.exam.domain.ExamResultStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Turns marks into a grade and grade points using the configured scale.
 *
 * <p>The scale is validated once, at construction, so a gap, a duplicate grade code or a list that
 * does not reach 0 percent fails application startup instead of producing a wrong grade later. The
 * percentage is computed with four decimals and compared half-up, which makes a boundary such as
 * 90 percent land in the higher band regardless of the marks denominator (45 of 50 or 90 of 100).
 */
@Component
public class ExamGrading {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal TEN = new BigDecimal("10");
    private static final int PERCENT_SCALE = 4;
    private static final int POINT_SCALE = 2;
    private static final int GRADE_MAX_LENGTH = 8;

    private final List<GradeBand> bands;

    public ExamGrading(ExamGradingProperties properties) {
        this.bands = validate(properties.gradeScale());
    }

    /** Grade of an attempt that was sat: the first band whose minimum the percentage reaches. */
    public Grade gradeFor(BigDecimal marksObtained, BigDecimal maxMarks) {
        BigDecimal percentage = percentage(marksObtained, maxMarks);
        return bands.stream()
                .filter(band -> percentage.compareTo(band.minPercent()) >= 0)
                .findFirst()
                .map(band -> new Grade(band.grade(), band.points()))
                .orElseThrow(() -> new IllegalStateException(
                        "No grade band covers " + percentage + " percent; "
                                + "app.exam.grade-scale must end with a band at 0."));
    }

    /** An absence is always worth zero points and takes the lowest band's grade. */
    public Grade absentGrade() {
        GradeBand lowest = bands.get(bands.size() - 1);
        return new Grade(lowest.grade(), BigDecimal.ZERO.setScale(POINT_SCALE, RoundingMode.UNNECESSARY));
    }

    public ExamResultStatus statusFor(BigDecimal marksObtained, BigDecimal passMarks) {
        return marksObtained.compareTo(passMarks) >= 0
                ? ExamResultStatus.PASS
                : ExamResultStatus.FAIL;
    }

    /** Percentage of the maximum, used for display and for band lookup. */
    public static BigDecimal percentage(BigDecimal marksObtained, BigDecimal maxMarks) {
        if (maxMarks == null || maxMarks.signum() <= 0) {
            throw new IllegalArgumentException("Maximum marks must be positive.");
        }
        return marksObtained.multiply(HUNDRED).divide(maxMarks, PERCENT_SCALE, RoundingMode.HALF_UP);
    }

    private static List<GradeBand> validate(List<GradeBand> declared) {
        if (declared == null || declared.isEmpty()) {
            throw new IllegalStateException(
                    "app.exam.grade-scale must define at least one grade band.");
        }
        List<GradeBand> sorted = new ArrayList<>(declared);
        Set<String> grades = new HashSet<>();
        for (GradeBand band : sorted) {
            if (band == null || band.minPercent() == null || band.points() == null) {
                throw new IllegalStateException(
                        "Each grade band needs min-percent and points.");
            }
            if (band.minPercent().signum() < 0
                    || band.minPercent().compareTo(HUNDRED) > 0) {
                throw new IllegalStateException(
                        "Grade band min-percent must be between 0 and 100.");
            }
            String grade = band.grade() == null ? "" : band.grade().trim();
            if (grade.isEmpty() || grade.length() > GRADE_MAX_LENGTH) {
                throw new IllegalStateException(
                        "Each grade band needs a grade of 1 to " + GRADE_MAX_LENGTH + " characters.");
            }
            if (band.points().signum() < 0 || band.points().compareTo(TEN) > 0) {
                throw new IllegalStateException("Grade band points must be between 0 and 10.");
            }
            if (!grades.add(grade)) {
                throw new IllegalStateException("Grade " + grade + " is defined more than once.");
            }
        }
        sorted.sort(Comparator.comparing(GradeBand::minPercent).reversed());
        for (int index = 1; index < sorted.size(); index++) {
            if (sorted.get(index).minPercent()
                    .compareTo(sorted.get(index - 1).minPercent()) >= 0) {
                throw new IllegalStateException(
                        "Grade bands must use distinct min-percent values.");
            }
        }
        if (sorted.get(sorted.size() - 1).minPercent().signum() != 0) {
            throw new IllegalStateException(
                    "app.exam.grade-scale must end with a band at 0 percent, "
                            + "otherwise a low score has no grade.");
        }
        return List.copyOf(sorted);
    }

    /** Grade code and the points it contributes to the GPA. */
    public record Grade(String grade, BigDecimal points) {
    }
}
