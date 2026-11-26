package com.college.erp.config;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configurable grading scale.
 *
 * <p>The bands are configuration rather than a table because a college changes them rarely and
 * rarely alone; a malformed list fails application startup through {@code ExamGrading} instead of
 * producing quietly wrong grades months later. Grade and points are snapshotted per result at write
 * time, so editing this list never rewrites marks already entered.
 */
@ConfigurationProperties(prefix = "app.exam")
public record ExamGradingProperties(List<GradeBand> gradeScale) {

    /** One band: every percentage at or above {@code minPercent} earns {@code grade}. */
    public record GradeBand(BigDecimal minPercent, String grade, BigDecimal points) {
    }
}
