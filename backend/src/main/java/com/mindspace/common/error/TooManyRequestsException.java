package com.mindspace.common.error;

/** Thrown when a caller exceeds a rate limit or a plan quota. */
public class TooManyRequestsException extends RuntimeException {
    public TooManyRequestsException(String message) {
        super(message);
    }
}
