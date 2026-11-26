package com.college.erp.exam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.college.erp.config.ExamGradingProperties;
import com.college.erp.config.ExamGradingProperties.GradeBand;
import com.college.erp.exam.domain.ExamResultStatus;
import com.college.erp.exam.service.ExamGrading;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExamGradingTest {

    private static final ExamGrading GRADING = gradingOf(
            band("90", "O", "10"),
            band("80", "A+", "9"),
            band("70", "A", "8"),
            band("60", "B+", "7"),
            band("50", "B", "6"),
            band("40", "C", "5"),
            band("0", "F", "0"));

    @Test
    void anExactBoundaryLandsInTheHigherBand() {
        // 45 of 50 is exactly 90 percent, and 44.99 is just under it.
        assertThat(GRADING.gradeFor(new BigDecimal("45.00"), new BigDecimal("50")).grade())
                .isEqualTo("O");
        assertThat(GRADING.gradeFor(new BigDecimal("44.99"), new BigDecimal("50")).grade())
                .isEqualTo("A+");
    }

    @Test
    void aPerfectAndAZeroScoreUseTheOutermostBands() {
        assertThat(GRADING.gradeFor(new BigDecimal("50"), new BigDecimal("50")).grade())
                .isEqualTo("O");
        assertThat(GRADING.gradeFor(new BigDecimal("0"), new BigDecimal("50")).grade())
                .isEqualTo("F");
        assertThat(GRADING.gradeFor(new BigDecimal("0"), new BigDecimal("50")).points())
                .isEqualByComparingTo("0");
    }

    @Test
    void anAbsenceIsAlwaysTheLowestGradeAndZeroPoints() {
        ExamGrading.Grade grade = GRADING.absentGrade();
        assertThat(grade.grade()).isEqualTo("F");
        assertThat(grade.points()).isEqualByComparingTo("0");
    }

    @Test
    void thePassMarkDecidesTheStatusNotTheGradeCode() {
        assertThat(GRADING.statusFor(new BigDecimal("20"), new BigDecimal("20")))
                .isEqualTo(ExamResultStatus.PASS);
        assertThat(GRADING.statusFor(new BigDecimal("19.99"), new BigDecimal("20")))
                .isEqualTo(ExamResultStatus.FAIL);
    }

    @Test
    void aScaleThatDoesNotReachZeroIsRejected() {
        assertThatThrownBy(() -> gradingOf(
                band("90", "O", "10"),
                band("40", "F", "0")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("0 percent");
    }

    @Test
    void aDuplicateGradeCodeIsRejected() {
        assertThatThrownBy(() -> gradingOf(
                band("90", "A", "10"),
                band("0", "A", "0")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("more than once");
    }

    @Test
    void bandsMayBeSuppliedInAnyOrder() {
        ExamGrading unsorted = gradingOf(
                band("0", "F", "0"),
                band("90", "O", "10"),
                band("50", "B", "6"));
        assertThat(unsorted.gradeFor(new BigDecimal("95"), new BigDecimal("100")).grade())
                .isEqualTo("O");
        assertThat(unsorted.gradeFor(new BigDecimal("60"), new BigDecimal("100")).grade())
                .isEqualTo("B");
        assertThat(unsorted.gradeFor(new BigDecimal("10"), new BigDecimal("100")).grade())
                .isEqualTo("F");
    }

    @Test
    void pointsOutsideZeroToTenAreRejected() {
        assertThatThrownBy(() -> gradingOf(band("0", "F", "11")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("between 0 and 10");
    }

    @Test
    void anEmptyScaleIsRejected() {
        assertThatThrownBy(() -> new ExamGrading(new ExamGradingProperties(List.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least one");
    }

    private static ExamGrading gradingOf(GradeBand... bands) {
        return new ExamGrading(new ExamGradingProperties(List.of(bands)));
    }

    private static GradeBand band(String minPercent, String grade, String points) {
        return new GradeBand(new BigDecimal(minPercent), grade, new BigDecimal(points));
    }
}
