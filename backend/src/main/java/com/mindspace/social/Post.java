package com.mindspace.social;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

/**
 * One post in the community feed.
 *
 * <p><b>On the two counter columns.</b> {@code likeCount} and
 * {@code commentCount} duplicate information that could be counted from the
 * likes and comments tables. They exist because the feed shows those numbers on
 * every post, and counting them per post per page load is the classic query
 * that works fine with fifty posts and falls over with fifty thousand. They are
 * updated with atomic SQL increments, never by reading and writing them in
 * Java - see {@link PostRepository}.
 *
 * <p><b>On {@code deletedAt}.</b> Deleting is soft. A moderator needs to be
 * able to look at what was removed, and a user who deletes a post in a bad
 * moment sometimes asks for it back.
 */
@Entity
@Table(name = "posts")
@Getter
@Setter
@NoArgsConstructor
public class Post {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID authorUserId;

    @Column(length = 2200)
    private String caption;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private PostVisibility visibility = PostVisibility.PUBLIC;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private ModerationStatus moderationStatus = ModerationStatus.APPROVED;

    @Column(nullable = false)
    private int likeCount = 0;

    @Column(nullable = false)
    private int commentCount = 0;

    @Column(nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    private Instant deletedAt;

    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** True only for a post that should appear in a feed. */
    public boolean isVisibleInFeeds() {
        return deletedAt == null && moderationStatus == ModerationStatus.APPROVED;
    }
}
