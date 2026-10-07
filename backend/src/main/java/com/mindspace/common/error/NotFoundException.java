package com.mindspace.common.error;

/** Thrown when a requested record does not exist, or the caller may not see it. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
