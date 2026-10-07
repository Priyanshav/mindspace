package com.mindspace.media;

/** The four sorts of file the platform accepts. Matches the media_assets CHECK constraint. */
public enum MediaKind {
    IMAGE,
    VIDEO,
    AUDIO,

    /**
     * Practitioner licence documents and similar.
     *
     * <p>Never served to another user by any endpoint. Reviewed by an
     * administrator through the verification screen, which audits every read.
     */
    DOCUMENT
}
