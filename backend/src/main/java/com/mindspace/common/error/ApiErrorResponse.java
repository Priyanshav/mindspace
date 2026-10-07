package com.mindspace.common.error;

import java.time.Instant;
import java.util.Map;

/**
 * The single shape of every error this API returns.
 *
 * <p>Having exactly one error shape means the frontend can write one error
 * handler instead of guessing what each endpoint returns when it fails.
 *
 * @param code       stable machine-readable code, e.g. "SLOT_TAKEN"
 * @param message    human-readable text safe to show a user
 * @param fieldErrors per-field validation messages, empty for non-validation errors
 * @param timestamp  when the error happened
 */
public record ApiErrorResponse(
        String code,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp
) {
    public static ApiErrorResponse of(String code, String message) {
        return new ApiErrorResponse(code, message, Map.of(), Instant.now());
    }

    public static ApiErrorResponse validation(Map<String, String> fieldErrors) {
        return new ApiErrorResponse(
                "VALIDATION_FAILED",
                "Some of the information provided needs a second look.",
                fieldErrors,
                Instant.now());
    }
}
