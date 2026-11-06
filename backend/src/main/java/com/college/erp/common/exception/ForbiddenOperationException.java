package com.college.erp.common.exception;

/** 403 — the caller is authenticated but not allowed to touch this record. */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
