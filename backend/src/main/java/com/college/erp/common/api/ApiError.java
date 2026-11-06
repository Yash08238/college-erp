package com.college.erp.common.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * Machine-readable error body carried inside {@link ApiResponse}.
 *
 * @param code stable, screaming-snake identifier clients may switch on (e.g. {@code NOT_FOUND})
 * @param message human-readable message safe to surface in the UI
 * @param details field-level validation errors, empty when not applicable
 */
@Schema(name = "ApiError")
public record ApiError(String code, String message, Map<String, String> details) {

    public ApiError {
        details = details == null ? Map.of() : Map.copyOf(details);
    }

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Map.of());
    }
}
