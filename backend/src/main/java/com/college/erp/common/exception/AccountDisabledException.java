package com.college.erp.common.exception;

/** 401 — credentials are valid but the account is deactivated. */
public class AccountDisabledException extends RuntimeException {

    public AccountDisabledException() {
        super("This account has been deactivated. Contact an administrator.");
    }
}
