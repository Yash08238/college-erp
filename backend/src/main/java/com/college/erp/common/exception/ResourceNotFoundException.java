package com.college.erp.common.exception;

/** 404 — the requested record does not exist. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Object id) {
        super(resource + " " + id + " was not found");
    }

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
