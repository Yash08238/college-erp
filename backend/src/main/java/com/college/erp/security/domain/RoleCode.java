package com.college.erp.security.domain;

import java.util.Arrays;

/**
 * The six fixed roles of the platform. The enum exists so role codes are compile-time constants
 * for call sites; the database {@code roles} table remains the source of truth for lookups.
 */
public enum RoleCode {
    SUPER_ADMIN("Super Admin"),
    ADMISSION_OFFICER("Admission Officer"),
    TIMETABLE_COORDINATOR("Timetable Coordinator"),
    FACULTY("Faculty"),
    ACCOUNTS_STAFF("Accounts Staff"),
    STUDENT("Student");

    private final String displayName;

    RoleCode(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static boolean isKnown(String code) {
        return Arrays.stream(values()).anyMatch(role -> role.name().equals(code));
    }
}
