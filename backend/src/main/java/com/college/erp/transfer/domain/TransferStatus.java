package com.college.erp.transfer.domain;

/** Lifecycle of a transfer request: raised by the student, decided once by Super Admin. */
public enum TransferStatus {
    PENDING,
    APPROVED,
    REJECTED;

    /** True once a decision has been recorded; a decided request can never be decided again. */
    public boolean isDecided() {
        return this != PENDING;
    }
}
