package com.college.erp.common.exception;

/** 409 — the operation collides with existing data (duplicate key, unique constraint). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
