package com.college.erp.common.api;

import java.time.Instant;

/**
 * The single response envelope used by every endpoint.
 *
 * <p>{@code success} is true only for 2xx responses; {@code error} is populated only when
 * {@code success} is false, so clients can branch on one field without inspecting HTTP codes.
 */
public record ApiResponse<T>(boolean success, T data, ApiError error, Instant timestamp) {

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(true, data, null, Instant.now());
    }

    public static ApiResponse<Void> failure(ApiError error) {
        return new ApiResponse<>(false, null, error, Instant.now());
    }
}
