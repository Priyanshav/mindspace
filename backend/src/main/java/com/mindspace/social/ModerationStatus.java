package com.mindspace.social;

/**
 * Whether a piece of user-written content may be shown.
 *
 * <p>Default is {@link #APPROVED}: posts appear immediately. Holding every post
 * for review would make the feed useless, and on a mental health platform a
 * delay between writing something difficult and seeing it appear reads as
 * rejection.
 *
 * <p>Content that trips the crisis keyword check is set to {@link #PENDING}
 * instead, so a human sees it before the feed does.
 */
public enum ModerationStatus {
    PENDING,
    APPROVED,
    REJECTED
}
