package com.mindspace.common.safety;

/**
 * How seriously to treat a piece of text.
 *
 * <p>Three levels rather than a simple yes/no, because the right response
 * differs. Someone writing "I've been really low this week" needs support
 * offered gently. Someone describing a plan needs crisis resources shown
 * immediately and a human notified.
 */
public enum CrisisLevel {

    /** Nothing matched. */
    NONE,

    /**
     * Distress language. Show the support banner, do not interrupt the user.
     */
    ELEVATED,

    /**
     * Explicit self-harm or suicidal language. Show crisis resources
     * prominently, hold the content for review, and record a safety event.
     */
    URGENT
}
