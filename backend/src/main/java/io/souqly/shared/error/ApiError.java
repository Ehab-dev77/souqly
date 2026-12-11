package io.souqly.shared.error;

import java.time.Instant;
import java.util.Map;

/** The single error shape every endpoint returns, so a client parses failures one way. */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors
) {

    public static ApiError of(int status, String error, String message, String path) {
        return new ApiError(Instant.now(), status, error, message, path, Map.of());
    }

    public static ApiError validation(String path, Map<String, String> fieldErrors) {
        return new ApiError(Instant.now(), 400, "VALIDATION_FAILED",
                "One or more fields are invalid", path, fieldErrors);
    }

    public static ApiError withDetails(int status, String error, String message, String path,
                                       Map<String, String> details) {
        return new ApiError(Instant.now(), status, error, message, path, details);
    }
}
