package com.mindspace.common.error;

/**
 * Thrown when the caller is authenticated but is not allowed to touch this
 * particular record. Distinct from Spring Security's permission check: this one
 * is the row-level "yes you may edit posts, but not THIS post" case.
 */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
