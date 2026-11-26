package com.college.erp.exam.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

/**
 * One student's marks in a marks-entry request.
 *
 * <p>{@code absent} defaults to false when omitted; a present student must carry {@code marks} and
 * an absent student must not, which the service enforces with a readable 400.
 */
public record MarkItemRequest(
        @NotNull Long studentId,
        Boolean absent,
        @PositiveOrZero @DecimalMin(value = "0.0") @Digits(integer = 4, fraction = 2)
        BigDecimal marks) {
}
