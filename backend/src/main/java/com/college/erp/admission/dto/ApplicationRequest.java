package com.college.erp.admission.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Create/update payload for an application, submitted by an admission officer. */
public record ApplicationRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must be at most 120 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid address")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @NotBlank(message = "Phone is required")
        @Pattern(regexp = "^[0-9+\\-]{6,20}$", message = "Phone must be 6-20 digits")
        String phone,

        @NotNull(message = "Date of birth is required")
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        @Size(max = 400, message = "Address must be at most 400 characters")
        String address,

        @NotNull(message = "Academic year is required")
        Long academicYearId,

        @NotNull(message = "Program is required")
        Long programId,

        @NotNull(message = "Batch is required")
        Long batchId,

        @NotNull(message = "Section is required")
        Long sectionId) {
}
