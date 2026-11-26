package com.college.erp.exam.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Exam setup: the subject, the section that sits it, and the marks policy. */
public record ExamRequest(
        @NotNull Long subjectId,
        @NotNull Long sectionId,
        @NotBlank @Size(max = 64) String name,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 4, fraction = 2)
        BigDecimal maxMarks,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 4, fraction = 2)
        BigDecimal passMarks) {
}
