package com.mindspace.exercises;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * A self-help exercise: a breathing pattern, a worksheet, a journal prompt.
 *
 * <p>The body is markdown rather than HTML. Exercises are written by
 * practitioners and platform staff, and accepting HTML from a user-facing form
 * means accepting script tags unless every path sanitises perfectly. Markdown
 * is rendered client-side with escaping on, so there is no way for the text to
 * become executable.
 *
 * <p>{@code source} separates OFFICIAL exercises from ones a practitioner
 * contributed. Practitioner submissions start as PENDING and are only published
 * after review, because "an exercise on a mental health platform" carries
 * implied endorsement.
 */
@Entity
@Table(name = "exercises")
@Getter
@Setter
@NoArgsConstructor
public class Exercise {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, length = 200)
    private String title;

    /** URL-friendly identifier, unique, so links can be readable and stable. */
    @Column(nullable = false, length = 200)
    private String slug;

    /** BREATHING, CBT_WORKSHEET, JOURNAL_PROMPT, GUIDED_MEDITATION or GROUNDING. */
    @Column(nullable = false, length = 25)
    private String kind;

    @Column(nullable = false, length = 400)
    private String summary;

    @Column(nullable = false)
    private String bodyMarkdown;

    /** Roughly how long it takes, so somebody with five minutes can filter. */
    private Short durationMinutes;

    @Column(nullable = false, length = 15)
    private String difficulty = "BEGINNER";

    /** OFFICIAL or PSYCHIATRIST. */
    @Column(nullable = false, length = 15)
    private String source = "OFFICIAL";

    private UUID createdByUserId;

    @Column(nullable = false, length = 15)
    private String moderationStatus = "APPROVED";

    /** Null until published. Being APPROVED is not the same as being live. */
    private Instant publishedAt;

    private UUID mediaAssetId;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** Only a published, approved exercise is shown to users. */
    public boolean isLive() {
        return "APPROVED".equals(moderationStatus) && publishedAt != null;
    }
}
