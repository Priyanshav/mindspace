package com.mindspace.content;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ContentItemRepository extends JpaRepository<ContentItem, UUID> {

    /**
     * A note on the {@code :kind IS NULL OR} shape used below.
     *
     * <p>It works here only because {@code :kind} is a string. Postgres falls
     * back to {@code text} for a parameter it cannot type, which is compatible
     * with the column, so the null case runs fine.
     *
     * <p>It does <b>not</b> work for a timestamp. The same shape in
     * {@code ChatMessageRepository} produced
     * {@code ERROR: could not determine data type of parameter $2} and a 500 on
     * every chatbot message. Do not copy this pattern for a date, an instant or
     * a uuid without testing the null case - see
     * {@link com.mindspace.chat.ChatMessageRepository#findVisible} for what to
     * do instead.
     */


    /**
     * The public library.
     *
     * <p>{@code :kind IS NULL OR} lets one query serve "everything", "just
     * video" and "just audio". Three near-identical methods would drift apart
     * the first time the published-and-not-deleted rule changed, and only two
     * of them would get fixed.
     */
    @Query("""
           SELECT c FROM ContentItem c
            WHERE c.moderationStatus = com.mindspace.social.ModerationStatus.APPROVED
              AND c.deletedAt IS NULL
              AND c.publishedAt IS NOT NULL
              AND c.visibility = com.mindspace.social.PostVisibility.PUBLIC
              AND (:kind IS NULL OR c.kind = :kind)
            ORDER BY c.publishedAt DESC
           """)
    Page<ContentItem> findPublished(@Param("kind") String kind, Pageable pageable);

    /** Everything one person has uploaded, whatever its state. */
    List<ContentItem> findByOwnerUserIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID ownerUserId);

    /** The review queue: uploads waiting for a decision, oldest first. */
    @Query("""
           SELECT c FROM ContentItem c
            WHERE c.moderationStatus = com.mindspace.social.ModerationStatus.PENDING
              AND c.deletedAt IS NULL
            ORDER BY c.createdAt ASC
           """)
    List<ContentItem> findAwaitingReview();

    long countByOwnerUserIdAndDeletedAtIsNull(UUID ownerUserId);

    /**
     * Adds one to the view count.
     *
     * <p>A direct UPDATE rather than load-add-save, for the same reason as the
     * usage counter: two people pressing play at once would otherwise each
     * read the same number and write the same number, and the count would
     * drift permanently low. It also avoids an optimistic-locking failure on
     * a popular item.
     */
    @Modifying
    @Query("UPDATE ContentItem c SET c.viewCount = c.viewCount + 1 WHERE c.id = :id")
    void incrementViewCount(@Param("id") UUID id);

    /**
     * Reads the view count straight from the database.
     *
     * <p>Needed because {@link #incrementViewCount} is a bulk UPDATE that goes
     * around the persistence context. The entity already loaded in memory still
     * holds the old number, so a response built from it reports a count one
     * behind - the item said 0 views after the first play and 1 after the
     * second, forever off by one.
     *
     * <p>This is the third time that trap has appeared in this codebase: the
     * same thing happened with the post like counter. The rule worth
     * remembering is that after a {@code @Modifying} query, any entity you are
     * already holding is stale, and the fix is to ask the database rather than
     * to adjust the copy in memory.
     */
    @Query("SELECT c.viewCount FROM ContentItem c WHERE c.id = :id")
    long currentViewCount(@Param("id") UUID id);
}
