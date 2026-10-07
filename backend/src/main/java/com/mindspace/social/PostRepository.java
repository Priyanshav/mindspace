package com.mindspace.social;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface PostRepository extends JpaRepository<Post, UUID> {

    /**
     * The public feed, newest first.
     *
     * <p>Only APPROVED and not deleted. Both conditions are written out rather
     * than hidden behind a Hibernate filter, so that reading this query tells
     * you exactly what a guest can see.
     */
    @Query("""
           SELECT p FROM Post p
            WHERE p.visibility = com.mindspace.social.PostVisibility.PUBLIC
              AND p.moderationStatus = com.mindspace.social.ModerationStatus.APPROVED
              AND p.deletedAt IS NULL
            ORDER BY p.createdAt DESC
           """)
    Page<Post> findPublicFeed(Pageable pageable);

    /**
     * The signed-in user's feed: their own posts plus posts from people they
     * follow.
     *
     * <p>Their own posts are included at every visibility, including PRIVATE,
     * because a private post is a note to themselves and they should see it.
     * Posts from people they follow are included at PUBLIC and FOLLOWERS but
     * never PRIVATE.
     */
    @Query("""
           SELECT p FROM Post p
            WHERE p.moderationStatus = com.mindspace.social.ModerationStatus.APPROVED
              AND p.deletedAt IS NULL
              AND (
                    p.authorUserId = :viewerUserId
                 OR (
                      p.visibility IN (
                        com.mindspace.social.PostVisibility.PUBLIC,
                        com.mindspace.social.PostVisibility.FOLLOWERS)
                      AND p.authorUserId IN (
                        SELECT f.id.followeeUserId FROM Follow f
                         WHERE f.id.followerUserId = :viewerUserId)
                    )
              )
            ORDER BY p.createdAt DESC
           """)
    Page<Post> findFollowingFeed(@Param("viewerUserId") UUID viewerUserId, Pageable pageable);

    /** One person's posts, for their profile page. */
    @Query("""
           SELECT p FROM Post p
            WHERE p.authorUserId = :authorUserId
              AND p.moderationStatus = com.mindspace.social.ModerationStatus.APPROVED
              AND p.deletedAt IS NULL
              AND (:includePrivate = true OR p.visibility <> com.mindspace.social.PostVisibility.PRIVATE)
            ORDER BY p.createdAt DESC
           """)
    Page<Post> findByAuthor(@Param("authorUserId") UUID authorUserId,
                            @Param("includePrivate") boolean includePrivate,
                            Pageable pageable);

    /** Posts the user has bookmarked. */
    @Query("""
           SELECT p FROM Post p
            WHERE p.deletedAt IS NULL
              AND p.id IN (SELECT s.id.postId FROM SavedPost s WHERE s.id.userId = :userId)
            ORDER BY p.createdAt DESC
           """)
    Page<Post> findSavedBy(@Param("userId") UUID userId, Pageable pageable);

    /** The moderation queue: anything held for review, oldest first. */
    List<Post> findByModerationStatusAndDeletedAtIsNullOrderByCreatedAtAsc(ModerationStatus status);

    /**
     * Adjusts a counter in the database, atomically.
     *
     * <p>This is written as one UPDATE rather than "load the post, add one,
     * save it" for a specific reason. Two people liking the same post at the
     * same moment both read 10, both write 11, and one like disappears. Letting
     * the database do the arithmetic makes that impossible, because the row is
     * locked for the duration of the statement.
     *
     * <p>{@code GREATEST(...)} is not used here; the schema has
     * {@code CHECK (like_count >= 0)} instead, so a bug that decrements too far
     * fails loudly rather than silently clamping and hiding itself.
     */
    @Modifying
    @Query("UPDATE Post p SET p.likeCount = p.likeCount + :delta WHERE p.id = :postId")
    void adjustLikeCount(@Param("postId") UUID postId, @Param("delta") int delta);

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = p.commentCount + :delta WHERE p.id = :postId")
    void adjustCommentCount(@Param("postId") UUID postId, @Param("delta") int delta);

    long countByAuthorUserIdAndDeletedAtIsNull(UUID authorUserId);
}
