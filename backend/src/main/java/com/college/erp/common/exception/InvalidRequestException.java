package com.college.erp.common.exception;

/** 400 — malformed or unsupported request parameters that Bean Validation cannot express. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
