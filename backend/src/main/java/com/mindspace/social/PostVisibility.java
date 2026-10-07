package com.mindspace.social;

/**
 * Who can see a post.
 *
 * <p>Chosen per post rather than per account, because the same person will want
 * to share a small win publicly and a hard week with only the people who
 * follow them.
 */
public enum PostVisibility {

    /** Anyone, including people who are not signed in. */
    PUBLIC,

    /** Only accounts that follow the author. */
    FOLLOWERS,

    /** Only the author. Useful as a private journal. */
    PRIVATE
}
