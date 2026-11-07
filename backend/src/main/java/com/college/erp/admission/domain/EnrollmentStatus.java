package com.college.erp.admission.domain;

/** Lifecycle of an enrollment. A student holds at most one ACTIVE enrollment (DB-enforced). */
public enum EnrollmentStatus {
    ACTIVE,
    TRANSFERRED,
    CLOSED
}
