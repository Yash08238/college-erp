package com.college.erp.security.port;

/**
 * Lets the security module ask the academic module whether an account is already referenced by
 * academic records, without depending on academic repositories directly.
 */
public interface UserReferenceChecker {

    boolean isReferenced(Long userId);
}
