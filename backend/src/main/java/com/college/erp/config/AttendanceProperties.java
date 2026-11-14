package com.college.erp.config;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Attendance policy. The threshold is a policy number, not a constant: institutions change it
 * between years, and the frontend must show the same value the server enforces.
 */
@Validated
@ConfigurationProperties(prefix = "app.attendance")
public record AttendanceProperties(
        @NotNull @DecimalMin("0.01") @DecimalMax("100.00") BigDecimal thresholdPercent) {
}
