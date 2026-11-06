package com.college.erp.common.exception;

/**
 * 409 — the request is well formed but violates a domain rule (for example deleting a record
 * that still has dependents). The message tells the caller what to do instead.
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
