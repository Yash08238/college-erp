package com.college.erp.exam.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Corrects one result; the reason is mandatory because the history row is permanent. */
public record ExamResultCorrectionRequest(
        @NotNull Boolean absent,
        @PositiveOrZero @DecimalMin(value = "0.0") @Digits(integer = 4, fraction = 2)
        BigDecimal marks,
        @NotBlank @Size(max = 400) String reason) {
}
