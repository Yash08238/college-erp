package com.college.erp.admission.domain;

import java.util.List;

/** Application screening state. Decisions are terminal — re-deciding is rejected. */
public enum ApplicationStatus {
    SUBMITTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED;

    /** A decision has been made and cannot be undone or repeated. */
    public boolean isDecided() {
        return this == APPROVED || this == REJECTED;
    }

    /** Statuses under which an application can still change or be decided. */
    public static List<ApplicationStatus> openStatuses() {
        return List.of(SUBMITTED, UNDER_REVIEW);
    }
}
