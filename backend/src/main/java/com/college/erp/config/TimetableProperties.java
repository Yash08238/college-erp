package com.college.erp.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Timetable generation policy.
 *
 * <p>Publishing materialises the weekly pattern as lecture rows for a bounded horizon only: a whole
 * academic year of sessions would be written ahead of time and invalidated by the next change. The
 * value is configuration, not a constant, because an institution decides how far ahead it publishes.
 */
@Validated
@ConfigurationProperties(prefix = "app.timetable")
public record TimetableProperties(@NotNull @Min(1) @Max(52) Integer generateWeeks) {
}
