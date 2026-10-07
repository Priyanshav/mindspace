package com.mindspace.common.ai;

/**
 * The AI provider could not be reached, or gave nothing back.
 *
 * <p>Its own exception type so the chat endpoint can answer 503 with a
 * try-again message, rather than falling into the generic 500 handler and
 * telling the user the platform is broken when a third party is having a bad
 * day.
 */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }
}
