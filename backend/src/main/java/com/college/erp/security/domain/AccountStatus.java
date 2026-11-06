package com.college.erp.security.domain;

/** Persisted account states. Only {@code ACTIVE} accounts may authenticate. */
public enum AccountStatus {
    ACTIVE,
    INACTIVE
}
