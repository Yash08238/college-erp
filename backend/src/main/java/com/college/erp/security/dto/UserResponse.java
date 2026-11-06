package com.college.erp.security.dto;

import com.college.erp.security.domain.UserAccount;
import java.time.Instant;

/** Account projection returned by the API; never the entity. */
public record UserResponse(
        Long id,
        String username,
        String email,
        String fullName,
        String role,
        String status,
        Instant createdAt,
        Instant updatedAt) {

    public static UserResponse from(UserAccount account) {
        return new UserResponse(
                account.getId(),
                account.getUsername(),
                account.getEmail(),
                account.getFullName(),
                account.getRole().getCode(),
                account.getStatus().name(),
                account.getCreatedAt(),
                account.getUpdatedAt());
    }
}
