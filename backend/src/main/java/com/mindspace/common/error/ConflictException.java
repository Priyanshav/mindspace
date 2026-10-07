package com.mindspace.common.error;

/**
 * Thrown when a request is valid but clashes with the current state of things,
 * for example booking a slot someone else just took, or logging a second mood
 * entry for the same day.
 */
public class ConflictException extends RuntimeException {
    private final String code;

    public ConflictException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
