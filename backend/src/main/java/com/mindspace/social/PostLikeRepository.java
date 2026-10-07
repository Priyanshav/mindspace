package com.mindspace.social;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PostLikeRepository extends JpaRepository<PostLike, UUID> {

    Optional<PostLike> findByUserIdAndTargetTypeAndTargetId(
            UUID userId, LikeTargetType targetType, UUID targetId);

    /**
     * The true number of likes, counted from the rows.
     *
     * <p>Used after a like is toggled, instead of re-reading
     * {@code posts.like_count}. The reason is a JPA trap worth knowing about.
     *
     * <p>The counter is updated with a {@code @Modifying} UPDATE, which changes
     * the database directly and does not touch the {@code Post} object already
     * loaded in the current transaction. A following {@code findById} returns
     * that same cached, now-stale object rather than going back to the
     * database - so the count handed to the client was always one behind.
     *
     * <p>Counting the rows avoids the cache entirely and has the added
     * property of being the actual truth, so if the denormalised counter ever
     * drifts, what the user sees after tapping is still right.
     */
    long countByTargetTypeAndTargetId(LikeTargetType targetType, UUID targetId);

    /**
     * Which of these posts the viewer has already liked.
     *
     * <p>Takes the whole page of post ids at once and returns the subset the
     * viewer liked. The alternative - one "have I liked this?" query per post -
     * is the N+1 query problem, and on a twenty-post feed it turns one page
     * load into twenty-one round trips.
     */
    @org.springframework.data.jpa.repository.Query("""
           SELECT l.targetId FROM PostLike l
            WHERE l.userId = :userId
              AND l.targetType = :targetType
              AND l.targetId IN :targetIds
           """)
    List<UUID> findLikedTargetIds(
            @org.springframework.data.repository.query.Param("userId") UUID userId,
            @org.springframework.data.repository.query.Param("targetType") LikeTargetType targetType,
            @org.springframework.data.repository.query.Param("targetIds") Collection<UUID> targetIds);
}
